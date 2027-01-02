<div align="center">

<img src="docs/logo.svg" alt="Bloonk" width="380">

**Clojure syntax for the [Blood](https://blood-lang.org) language.**

[Website](https://esshka.github.io/bloonk/) · [Get started](#get-started) · [Guide](GUIDE.md) · [Examples](examples) · [Changelog](CHANGELOG.md)

</div>

Bloonk turns a `.bloonk` file into plain Blood source that you can read.
Then Blood checks the types, ownership, effects and proofs, and makes a native program.
There is no virtual machine and no garbage collector.

> [!WARNING]
> **This is an early version.** Blood is pre-alpha, and Bloonk is younger. Both will change.
> Many parts of Clojure are [not here yet](#what-works).

You write this:

```clojure
(ns demo.sum)

(defn sum-to [n :- i64] :- i64
  {:pre [(>= n 0)] :post [(>= % n)]}
  (loop [i 0, acc 0]
    (if (> i n)
      acc
      (recur (inc i) (+ acc i)))))
```

Bloonk writes this:

```rust
namespace demo.sum

pub fn sum_to(n: i64) -> i64
    requires (n >= 0)
    ensures { _PERCENT_ => (_PERCENT_ >= n) }
{
    loop (i: i64 = 0, acc: i64 = 0) {
        if (i > n) {
            break acc
        } else {
            continue((i + 1), (acc + i))
        }
    }
}
```

## Get started

```sh
curl -fsSL https://blood-lang.org/install.sh | sh -s -- --version 0.0.30
export PATH="$HOME/.blood/bin:$PATH"

git clone https://github.com/esshka/bloonk && cd bloonk
blood build bloonk.main -o bloonk
./bloonk run examples/hello.bloonk
```

Bloonk is tested on macOS with Apple silicon. On Linux, the unit tests and the main checks of 0.37.0 passed in a Debian container. Not all checks run there yet, and nobody ran 0.38.0 there.

To start your own program, make a folder with two files:

```sh
mkdir hello
echo 'Package { name: "hello" }' > hello/package.blood
cat > hello/hello.bloonk <<'END'
(ns hello.main)

(defn main []
  (println "Hello, world!"))
END
./bloonk run hello/hello.bloonk
```

## Try code line by line

The quickest way is the [REPL on the website](https://esshka.github.io/bloonk/#repl). It runs in your browser, on plain data. The real one also has types and Blood code:

```text
$ ./bloonk repl
Write code, or `:quit`.
user=> (def years [41 7])
#'user/years
user=> (defn older [n] (+ n 1))
#'user/older
user=> (map older years)
[42 8]
```

`./bloonk repl FILE.bloonk` starts with the code of your file. A simple line, such as a call of your function, runs at once. Each other line becomes a small library that Blood checks and compiles, which takes about half a second. The [guide](GUIDE.md#the-repl) has the rest.

`./bloonk nrepl` does the same for your editor. It is an nREPL server, so tools for Clojure can connect to it. The [guide](GUIDE.md#editors) shows how, for VS Code with Calva.

`./bloonk dev FILE.bloonk` keeps your program alive, and takes each change of your files. From another terminal, `./bloonk eval FILE.bloonk '(older years)'` asks it, and a call answers in 0.02 seconds. A failure shows its place and its values, and the program waits there: you can ask inside of the call, repair the code, and go on. You can also keep drafts of a function, compare them on this data, and write the best one into the file. Your tests run by themselves after each save. With `./bloonk dev --page FILE.bloonk`, a page in your browser shows what lives in the program, and what your agent does now. The [guide](GUIDE.md#a-live-program) has the rest.

## For coding agents

A plugin teaches your agent to write Bloonk with a live program: ask a small question, look at the value, then write the code.

```sh
# Claude Code
claude plugin marketplace add esshka/bloonk
claude plugin install bloonk@bloonk

# Codex
codex plugin marketplace add esshka/bloonk
codex plugin add bloonk@bloonk
```

| Skill | Teaches |
|---|---|
| [bloonk-repl-driven-dev](plugin/skills/bloonk-repl-driven-dev/SKILL.md) | the loop with `bloonk dev` and `bloonk eval`, and how to find a mistake with it |
| [bloonk-language](plugin/skills/bloonk-language/SKILL.md) | the forms, and what to write in place of habits from Clojure that fail |
| [bloonk-verify](plugin/skills/bloonk-verify/SKILL.md) | the messages, failures, tests with no real files, contracts, properties and models |

The agent needs `bloonk` on your `PATH`. For another agent, copy the folders in `plugin/skills` to the place where it looks for skills.

## What you get

- **Types when you want them.** `(defn older [user years] ..)` works on plain maps, keywords and EDN, as in Clojure. Add `:- User`, and Blood checks it before the program runs.
- **Mistakes stop early.** A missing `match` case, a number out of range or a `:linear` value that you forgot to close is refused before the program runs. The error shows your own line.
- **Values never change.** `conj` and `assoc` work in place when nobody else uses the value, and on a copy when somebody does. Bloonk decides, and Blood checks it.
- **Your own macros.** `defmacro` works as in Clojure. A macro runs while Bloonk compiles, and Blood checks the code that it makes. An error in that code still shows your own line.
- **No hidden outside world.** A function says that it needs files, a clock or your own service. `provide` decides who gives it: the real thing in the program, and memory in a test.
- **Bloonk inside Blood.** Write Clojure code in the text of a Blood function, with `@derive(bloonk.Code)`. Blood compiles it during its own build, with no other tool. The [guide](GUIDE.md#bloonk-inside-a-blood-file) shows how.
- **Blood code is one call away.** `(std.text.trim s)` works with no bindings. Bloonk reads the signature and adds `move`, `.clone()`, `?`, `needs` and `fails`.
- **Proofs.** `defproperty` tries random values. `defmodel` visits every state of a small model.

`./bloonk test examples/airlock.bloonk` says:

```text
airlock: Proved for all 3 states and 4 steps of the model
airlock: 1 broken twin(s) Violated, as they must be
toggle-twice: no counterexample in 200 random cases (this is not a proof)
```

A proof is about the model, not about other code. The [guide](GUIDE.md#proofs) explains it.

## What works

| Today | Not yet |
|---|---|
| functions, more than one list of parameters, `& more`, `{:keys [a] :or {a 1}}`, `[a b :as all]` | |
| `loop`, `cond`, `case`, `if-let`, `for`, `doseq`, `->`, `some->`, `letfn` | |
| [lazy sequences](GUIDE.md#lazy-sequences): `lazy-seq`, `iterate`, `cycle`, `(range)`, `(for [x (range)] ..)` | `realized?` |
| [protocols and records](GUIDE.md#protocols-and-records): `defprotocol`, `defrecord`, `extend-type`, `reify` | methods of `Object`, such as `toString` |
| [traits](GUIDE.md#traits-protocols-for-types), which are protocols for types: `deftrait`, and `extend-type` with your types and the traits of Blood | |
| [methods](GUIDE.md#methods): `defmulti`, `defmethod`, also [in other files](GUIDE.md#methods-in-other-files), and [`derive`, `isa?`, `prefer-method`](GUIDE.md#tags-that-are-a-kind-of-other-tags) | `remove-method`, `methods` |
| about 170 [functions of Clojure](GUIDE.md#functions-and-macros-of-clojure): `range`, `sort-by`, `group-by`, `update`, `format` .. | |
| [transducers](GUIDE.md#transducers): `transduce`, `(into [] (map f) xs)`, `reduced`. The compiler makes one loop from the steps | `random-sample` |
| `clojure.string`, and patterns such as `#"\s+"` | |
| [libraries](GUIDE.md#other-libraries-of-clojure): `clojure.set`, `clojure.walk`, `clojure.data`, `clojure.math`, `clojure.edn`, `clojure.pprint`, and `testing` and `are` of `clojure.test` | `clojure.zip`, `clojure.data.json` |
| a REPL: `bloonk repl FILE.bloonk`, with `(doc map)`, `(apropos "sort")` and the Tab key | |
| a server for editors: `bloonk nrepl`. It completes names, and shows what they do and where they are | |
| a live program that takes each change of the files: `bloonk dev`, `bloonk eval`, and [a page](GUIDE.md#a-page-to-watch) that shows it to people | |
| a failure that shows its place and its values, and tests that run after each save | |
| [a plugin](#for-coding-agents) for Claude Code and Codex | |
| WebAssembly: `bloonk build FILE.bloonk --target wasm` | |
| functions as values, `partial`, `comp`, `apply` | |
| your own macros, also from another file | |
| `try`, `catch`, `finally`, and failures with types | |
| services, layers, `provide`, `defer` | |
| tasks: `pmap`, `pvalues`, `race`, `with-timeout` | |
| [channels](GUIDE.md#channels), as in `core.async`: `go`, `chan`, `alts!`, `pipeline`, `mult`, `pub`, `(chan 10 (map f))`, also in WebAssembly | `mix` |
| [transactions](GUIDE.md#transactions): `ref`, `dosync`, `alter` | `agent`, watches |
| [a sandbox](GUIDE.md#a-sandbox-for-code-that-you-do-not-trust) for code from agents and users, with effects: `perform`, `handle` | `perform` in compiled code |
| structs, enums, `match`, types with rules | |
| vectors, maps, sets, keywords, EDN | |
| `deftest`, contracts, models, properties | |
| calls to Blood functions, methods and fields | |
| [Bloonk code inside a Blood file](GUIDE.md#bloonk-inside-a-blood-file) | tasks and your own macros there |

The [guide](GUIDE.md) has every form, and a list of the [differences from Clojure](GUIDE.md#different-from-clojure).

## Examples

| File | Shows |
|---|---|
| [hello](examples/hello.bloonk) | the smallest program |
| [sum](examples/sum.bloonk) | contracts with `:pre` and `:post` |
| [numbers](examples/numbers.bloonk) | loops, `cond` and text |
| [collections](examples/collections.bloonk) | vectors and maps |
| [lazy](examples/lazy.bloonk) | lists with no end |
| [transducers](examples/transducers.bloonk) | the same steps for many results |
| [records](examples/records.bloonk) | records, protocols and `reify` |
| [shapes](examples/shapes.bloonk) | structs, enums, types with rules, JSON |
| [traits](examples/traits.bloonk) | functions for types: `deftrait`, `extend-type` with `Show` and `Ord` |
| [functions](examples/functions.bloonk) | functions that you store, pass and return |
| [daily](examples/daily.bloonk) | `{:keys [a]}`, `& more`, `if-let`, `case`, `doseq` |
| [orders](examples/orders.bloonk) | `for`, `update`, `group-by`, `sort-by`, `some->` |
| [text](examples/text.bloonk) | `clojure.string`, sets, `:or`, `:as` |
| [libraries](examples/libraries.bloonk) | `clojure.set`, `clojure.walk`, `clojure.data`, `clojure.math`, `print-table`, `are` |
| [macros](examples/macros.bloonk) | your own macros |
| [edn](examples/edn.bloonk) | code with no types: maps, keywords and EDN |
| [users](examples/users.bloonk) | a struct that goes to EDN and back |
| [failures](examples/failures.bloonk) | `throw`, `try`, `catch`, `finally` |
| [services](examples/services.bloonk) | one program with files, and with memory in its tests |
| [tasks](examples/tasks.bloonk) | work that runs at the same time |
| [channels](examples/channels.bloonk) | tasks that send values to each other |
| [refs](examples/refs.bloonk) | money that moves between accounts, all or nothing |
| [agent](examples/agent.bloonk) | code from an agent, which can only do what the program allows |
| [lines](examples/lines.bloonk) | files, and calls to Blood code |
| [airlock](examples/airlock.bloonk) | a model and its proof |

## How Bloonk itself is checked

Blood checks each program that Bloonk makes: a mistake in Bloonk cannot break the memory safety of your program. The core of Bloonk has its own checks too:

| What must be true | How it is checked | Kind |
|---|---|---|
| Commands at the same time on one package never build wrong files, also when one crashes | [a model](verify/at-once.bloonk) with three commands, in Bloonk itself | **proved**, for all states of the model |
| An editor stops only its own line, also when others send lines at the same time | [a model](verify/stop-line.bloonk) with three editors, in Bloonk itself | **proved**, for all states of the model |
| A function never hangs on its own channels | [a model](verify/channels.bloonk) with three tasks that do everything in every order, in Bloonk itself | **proved**, for all states of the model |
| Channels do the same as in `core.async`, also in WebAssembly and in the REPL of the website | [random programs](test/channels.clj) run in both | tested |
| Code in a sandbox cannot stop, crash or fill the program around it | [attacks](test/attacks.bloonk), and each function with bad values | tested |
| No text can break the REPL of the website | [thousands of broken lines](test/page_lines.mjs) | tested |
| Each channel of a `mult` or a `pub` gets each value, and a slow one stops the others only when it must | [a model](verify/mult.bloonk) with three channels, in Bloonk itself | **proved**, for all states of the model |
| A `>!` into a channel with a transducer goes on when the steps are done, and nobody waits for nothing | [a model](verify/chan-flow.bloonk) with three tasks, in Bloonk itself | **proved**, for all states of the model |
| No read sees a value from a transaction that is not finished | [a model](verify/refs.bloonk) with two transactions that can fail at each step, in Bloonk itself | **proved**, for all states of the model |
| Transactions and atoms do the same as in Clojure | [random transactions and atoms](test/refs.clj) run in both | tested |
| A REPL session gives the same answers as in Clojure, also after a crash | [random sessions](test/repl.clj) run in both | tested |
| The REPL of the website gives the same answers as Clojure | [random sessions](test/repl.clj) and [expressions](test/random.clj) run in both | tested |
| Code in the text of a Blood function gives the same as in Clojure | the same [fixed forms](test/forms.clj) and random [expressions](test/random.clj) run in both | tested |
| A live program never answers with old code | [files that change](test/dev.sh), also with mistakes in them | tested |
| Only somebody with the address sees the page of `bloonk dev --page`, and no visitor stops a question | [wrong, slow and silent visitors](test/watch.mjs), and a real browser | tested |
| The skills for agents say what is true | [each example in them](test/skills.mjs) runs | tested |
| An editor gets the same answers as from the nREPL server of Clojure | [the same messages](test/nrepl.clj) go to both | tested |
| Each name of Clojure in Bloonk has a text with the right parameters, and each example with an answer is true | [the names in the compiler and all calls](test/docs.clj). These examples run in Clojure, in a program and on the website | tested |
| A program means the same in Bloonk and in Clojure | more than 1,600 [fixed forms](test/forms.clj), and random [expressions](test/random.clj), [whole programs](test/programs.clj), [programs of more than one file](test/files.clj) and [facts with methods](test/methods.clj) run in both | tested |
| The compiler never crashes, and never makes text with open brackets | [thousands of broken programs](compiler/laws_tests.blood) | tested |
| Plain data, numbers, atoms and copies follow their laws | [random values](runtime/laws_tests.blood) against simple versions | tested |
| These checks can find mistakes | [more than a hundred breaks on purpose](verify/mutants.blood), and all are found | tested |

A proof is about the model. The other checks find mistakes, but they cannot show that there are none.

## Work on Bloonk

Bloonk is written in Blood.

- `compiler/`: the steps are `read`, `analyze`, `adapt` and `emit`, and each one is a file. Tests sit next to the code.
- `core/`: the macros, the functions that call a function of the user, and the libraries of Clojure, written in Bloonk. After a change there, run `./bloonk macros core/macros.bloonk`, or the same with `functions.bloonk` or `libraries.bloonk`, and then `runtime/embed.sh`. `docs.clj` has the text for each name, and needs only `runtime/embed.sh`.
- `runtime/`: the code behind plain data. After a change there, run `runtime/embed.sh`.
- `verify/`: the proofs, and the breaks on purpose. After a change in the core, run `cd verify && blood run verified.mutants.main`.
- `plugin/`: the skills for coding agents. Give `plugin/.claude-plugin/plugin.json` the version of `package.blood` at each release.
- `package.sh` makes the Blood package for [code inside a Blood file](GUIDE.md#bloonk-inside-a-blood-file). At a release, it becomes the tag `lib-vX.Y.Z`.
- `examples/`, `test/`, and `docs/` for the website. Its REPL is `docs/play.wasm`: after a change in `compiler/` or `runtime/`, run `docs/build.sh`.

`test/all.sh` runs every check. It also runs eighteen of the examples on real Clojure, which must agree, so it needs `clojure`. For the website and WebAssembly it needs `node` and `wasm-ld`.

## License

[MIT](LICENSE). The website uses the [OpenMono](docs/fonts/OFL.txt) typeface.

Bloonk is an independent project. It is not made by the Blood team.
