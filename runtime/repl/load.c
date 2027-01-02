// Made by Bloonk: loads a library with one line of a REPL, and reads the next line.
#define _GNU_SOURCE
#include <dlfcn.h>
#include <fcntl.h>
#include <signal.h>
#include <stdint.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <sys/time.h>
#include <unistd.h>
#ifdef __APPLE__
#include <editline/readline.h>
#endif

static void *find(const char *path, const char *name) {
    void *library = dlopen(path, RTLD_NOW | RTLD_LOCAL);
    void *f = library ? dlsym(library, name) : 0;
    if (!f) fprintf(stderr, "bloonk: %s\n", dlerror());
    return f;
}

static uint64_t (*session)(uint64_t);
static uint64_t state;
static pid_t own;

uint64_t host_start(const char *path) {
    session = (uint64_t (*)(uint64_t))find(path, "bloonk_start");
    if (!session) return 0;
    state = session(0);
    own = getpid();
    return state;
}

// Blood ends a program that crashed with `_exit`, and this one comes before the one of the system. So the session can still write
// down what the code got from outside. A process that the code starts has another number.
_Noreturn void _exit(int code) {
    if (own && own == getpid()) {
        own = 0;
        session(state);
    }
    void (*end)(int) = (void (*)(int))dlsym(RTLD_NEXT, "_exit");
    for (;;) end(code);
}

static volatile sig_atomic_t is_stopped;

static void stop(int number) { (void)number; is_stopped = 1; }

// A library runs its line when it gets no text. With a table of functions, it can run a text too.
typedef int32_t (*step)(const uint8_t *text, size_t size);
static step table;

// While the REPL waits, Ctrl-C removes the text that is not complete. While Bloonk compiles a line, that line does not run any more.
// While the code runs, it ends the program, and `bloonk repl` starts it again. Gives 4 when it came before the code.
static int32_t run(step f, const uint8_t *text, size_t size) {
    signal(SIGINT, SIG_DFL);
    // Only now no signal can come between this question and the code.
    int32_t result = is_stopped ? 4 : f(text, size);
    signal(SIGINT, stop);
    return result;
}

int32_t host_step(const char *path, int32_t has_table) {
    step f = (step)find(path, "bloonk_step");
    if (!f) return 1;
    if (has_table) table = f;
    return run(f, 0, 0);
}

// Takes only the table of a library.
int32_t host_take(const char *path) {
    table = (step)find(path, "bloonk_step");
    return table ? 0 : 1;
}

int32_t host_has_table(void) { return table ? 1 : 0; }

// Runs a line with no compiler, or gives 2 when it needs one.
int32_t host_run(const uint8_t *text, size_t size) { return table ? run(table, text, size) : 2; }

void host_forget(void) { table = 0; }

// Where the lines come from.
static int input;

// For a server, the program itself must not read what the server sends, so its own input is empty.
void host_detach(void) {
    input = fcntl(0, F_DUPFD_CLOEXEC, 3);
    int empty = open("/dev/null", O_RDONLY);
    dup2(empty, 0);
    close(empty);
}

// Reads `size` bytes, or gives 1 when the server is gone.
int32_t host_text(uint8_t *out, size_t size) {
    while (size > 0) {
        ssize_t got = read(input, out, size);
        if (got <= 0) return 1;
        out += got;
        size -= (size_t)got;
    }
    return 0;
}

static int64_t read_line(const char *prompt, uint8_t *out, size_t size);

// `readline` starts its read again after one signal, so more of them come until it ends.
static void stop_read(int number) {
    struct itimerval soon = {{0, 10000}, {0, 10000}};
    if (number == SIGINT) {
        is_stopped = 1;
        setitimer(ITIMER_REAL, &soon, 0);
    }
}

// The length of the next line, -1 at the end, -2 when it is longer than `size`, or -3 after a Ctrl-C of a person, also one that comes
// before the terminal has its usual mode again. A later one stays for `run`.
int64_t host_line(const char *prompt, uint8_t *out, size_t size) {
    int is_person = isatty(0);
    is_stopped = 0;
    // `signal` would start the read again.
    struct sigaction on_stop = {.sa_handler = is_person ? stop_read : SIG_IGN}, old;
    struct itimerval none = {{0, 0}, {0, 0}};
    sigaction(SIGALRM, &on_stop, &old);
    sigaction(SIGINT, &on_stop, 0);
    // One that came before `stop_read` was ready does not end a read.
    int64_t n = is_person && is_stopped ? -1 : read_line(prompt, out, size);
    if (!is_person) is_stopped = 0;
    signal(SIGINT, stop);
    setitimer(ITIMER_REAL, &none, 0);
    sigaction(SIGALRM, &old, 0);
    if (is_person && is_stopped) {
        is_stopped = 0;
        if (n == -1) putchar('\n');
        fflush(stdout);
        n = -3;
    }
    return n;
}

#ifdef __APPLE__
#include <spawn.h>
#include <sys/wait.h>
extern char **environ;
static char *bloonk, *work, *same;
static FILE *names;

// The Tab key: `bloonk repl --names WORK PART` tells what stands there next, and then a name on each line.
static char *next_line(void) {
    char *line = 0;
    size_t room = 0;
    ssize_t n = getline(&line, &room, names);
    if (n > 0) { line[n - 1] = 0; return line; }
    free(line);
    return 0;
}

static char *next_name(const char *part, int state) {
    static pid_t pid;
    if (state == 0) {
        int ends[2];
        if (pipe(ends)) return 0;
        posix_spawn_file_actions_t to;
        posix_spawn_file_actions_init(&to);
        posix_spawn_file_actions_adddup2(&to, ends[1], 1);
        posix_spawn_file_actions_addclose(&to, ends[0]);
        posix_spawn_file_actions_addopen(&to, 2, "/dev/null", O_WRONLY, 0);
        char *argv[] = {bloonk, "repl", "--names", work, (char *)part, 0};
        int failed = posix_spawnp(&pid, bloonk, &to, 0, argv, environ);
        posix_spawn_file_actions_destroy(&to);
        close(ends[1]);
        if (failed) { close(ends[0]); return 0; }
        names = fdopen(ends[0], "r");
        free(same);
        same = next_line();
    }
    char *line = next_line();
    if (line) return line;
    fclose(names);
    waitpid(pid, 0, 0);
    return 0;
}

static char **complete(const char *part, int start, int end) {
    (void)start; (void)end;
    rl_attempted_completion_over = 1;
    struct sigaction old, none = {.sa_handler = SIG_IGN};
    sigaction(SIGINT, &none, &old);
    char **all = rl_completion_matches(part, next_name);
    sigaction(SIGINT, &old, 0);
    // The library puts in what the names share, also when that is less than `part`.
    if (all) { free(all[0]); all[0] = strdup(same); }
    return all;
}

void host_names(const char *path, const char *folder) {
    bloonk = strdup(path);
    work = strdup(folder);
    rl_attempted_completion_function = complete;
    rl_completer_word_break_characters = " \t\n()[]{}\"`~^;,";
}
#else
void host_names(const char *path, const char *folder) { (void)path; (void)folder; }
#endif

static int64_t read_line(const char *prompt, uint8_t *out, size_t size) {
#ifdef __APPLE__
    if (isatty(0)) {
        char *line = readline(prompt);
        if (!line) return -1;
        size_t n = strlen(line);
        if (n > 0) add_history(line);
        if (n <= size) memcpy(out, line, n);
        free(line);
        return n <= size ? (int64_t)n : -2;
    }
#else
    if (isatty(0)) { fputs(prompt, stdout); fflush(stdout); }
#endif
    // One byte at a time: after a crash, the next host reads on from here.
    size_t n = 0;
    uint8_t c;
    ssize_t got;
    while ((got = read(input, &c, 1)) == 1 && c != '\n') {
        if (n < size) out[n] = c;
        n++;
    }
    if (got <= 0 && n == 0) return -1;
    return n <= size ? (int64_t)n : -2;
}
