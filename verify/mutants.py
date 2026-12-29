"""Breaks copies of Bloonk on purpose, one place at a time. The laws and the random programs must find each break.

A check that never failed proves nothing. Usage: python3 verify/mutants.py
"""
import concurrent.futures
import pathlib
import shutil
import subprocess
import sys
import tempfile

ROOT = pathlib.Path(__file__).resolve().parent.parent
BLOOD = str(pathlib.Path.home() / ".blood/bin/blood")
RL = "runtime/laws_tests.blood"
CL = "compiler/laws_tests.blood"
# Random whole programs, and the seed that has one which shows the break.
PROGRAMS = "programs "
# The same for random REPL sessions.
SESSION = "session "
# The editor server against the real one of Clojure.
EDITOR = "editor "
WL = "compiler/wire_tests.blood"

# What is wrong, the file, the right code, the broken code, and the laws that must find it.
MUTANTS = [
('mod keeps the sign of the first number','runtime/data.blood','.Int(std.i64.rem_floor(x, y))','.Int(x % y)',RL),
('a sum that is too big turns around','runtime/data.blood','.Int((try std.i64.checked_add(x, y)).ok() ?? fail bad(TOO_BIG))','.Int(std.i64.wrapping_add(x, y))',RL),
('dissoc does nothing','runtime/data.blood','            let _ = entries.shift_remove(k)\n','',RL),
('the hash of a map depends on the order','runtime/data.blood','h = std.u64.wrapping_add(h, mix(std.Hash.hash(ks[i]), std.Hash.hash(xs[i])))','h = mix(h, mix(std.Hash.hash(ks[i]), std.Hash.hash(xs[i])))',RL),
('a keyword becomes text on its way to a task','runtime/atom.blood','        .Key(s) => .Key(s.clone()),\n        .Sym(s) => .Sym(s.clone()),\n        .List(xs) => .List([keep','        .Key(s) => .Text(s.clone()),\n        .Sym(s) => .Sym(s.clone()),\n        .List(xs) => .List([keep',RL),
('swap! reads the atom before it takes the lock','runtime/atom.blood','    a.with { k =>\n        let all: Vec<Val> = [kept(k)]','    let old = deref(a)\n    a.with { k =>\n        let all: Vec<Val> = [old.clone()]',RL),
('the EDN reader forgets the end of the text','runtime/edn.blood','        if r.i >= r.text.len() { fail bad_at(r, at, "this bracket is never closed") }\n','',RL),
('an empty list in a template','compiler/quote.blood','    if items.is_empty() { return }\n','',CL),
('a bracket is missing in the Blood text','compiler/emit.blood','            put(mut w, "continue(")\n            commas(mut w, xs)\n            put(mut w, ")")','            put(mut w, "continue(")\n            commas(mut w, xs)',CL),
('a pattern with no end is not refused','compiler/pattern.blood','        if i >= items.len() { fail problem(at, "`&` needs one name after it, at the end of the pattern") }\n','',CL),
('assoc makes the new values before the old struct','compiler/adapt.blood','if base.is_empty() || base[0].expr is .Name(_) || fields.all({ f => is_still(f.value) }) {','if fields.len() > 0 || is_still(n) {',PROGRAMS+'4'),
('errdefer runs without a failure too','compiler/analyze.blood','expr: .Defer { word, step:','expr: .Defer { word: "defer", step:',PROGRAMS+'3'),
('the values of pvalues change places','compiler/task.blood','let values = [if tasks[i].returns == tasks[i].ty { name_node(at, names[i]) } else { back(at, tasks[i].ty, names[i]) } for i in 0..count]','let values = [if tasks[count - 1 - i].returns == tasks[count - 1 - i].ty { name_node(at, names[count - 1 - i]) } else { back(at, tasks[count - 1 - i].ty, names[count - 1 - i]) } for i in 0..count]',PROGRAMS+'3'),
('a REPL uses the first definition of a name','compiler/session.blood','for j in i + 1..forms.len() { is_old','for j in 0..i { is_old',SESSION+'1'),
('a REPL forgets the values after a crash','runtime/repl/session.blood.in','    std.sys.Fs.write_atomic(SAVED, bloonk.data.edn(bloonk.data.table(all)))?\n','',SESSION+'1'),
('a REPL calls the old function after a new defn','runtime/repl/host.blood.in','            0 => Load.forget(),\n','            0 => (),\n',SESSION+'1'),
('an if with no compiler takes the wrong branch','runtime/repl/session.blood.in','if bloonk.data.is_true(eval(names, xs[1])?) { return','if !bloonk.data.is_true(eval(names, xs[1])?) { return',SESSION+'1'),
('a mark that comes in two parts is lost','compiler/wire.blood','            bytes.consume(whole_letters(bytes, at))\n','            bytes.consume(bytes.len())\n',WL),
('a letter is cut in two','compiler/wire.blood','return if size > back { end - back } else { end }','return end',WL),
('a mistake is one line too low in the editor','compiler/nrepl.blood','std.text.repeat("\\n", job.line - 1)','std.text.repeat("\\n", job.line)',EDITOR+'0'),
('an editor stops the wrong line','compiler/nrepl.blood','        if id is .Some(x) && d.turns[i].to.id != x { continue }\n','',EDITOR+'0'),
]


def find(mutant):
    name, file, right, broken, laws = mutant
    with tempfile.TemporaryDirectory() as folder:
        copy = pathlib.Path(folder) / "bloonk"
        copy.mkdir()
        for part in ("compiler", "core", "runtime", "test"):
            shutil.copytree(ROOT / part, copy / part)
        shutil.copy(ROOT / "package.blood", copy)
        code = (copy / file).read_text()
        if code.count(right) != 1:
            return False, f"the code for this mutant changed: {name}"
        (copy / file).write_text(code.replace(right, broken))
        if file.startswith("runtime"):
            subprocess.run(["sh", "runtime/embed.sh"], cwd=copy, check=True)
        if laws.startswith((PROGRAMS, SESSION, EDITOR)):
            built = subprocess.run([BLOOD, "build", "bloonk.main", "-o", "bloonk"], cwd=copy, capture_output=True, text=True)
            if built.returncode != 0:
                return False, f"this copy does not compile: {name}"
            kind, seed = laws.split()
            script, count = ("test/programs.clj", "12") if kind == "programs" else ("test/repl.clj", "25")
            command = ["clojure", "-M", script, "./bloonk", seed, count]
            if kind == "editor":
                command = ["clojure", "-Sdeps", '{:deps {nrepl/nrepl {:mvn/version "1.3.1"}}}', "-J-Djdk.attach.allowAttachSelf", "-M", "test/nrepl.clj", "./bloonk"]
            out = subprocess.run(command, cwd=copy, capture_output=True, text=True).stdout
            is_found = "DIFFERENT" in out
            return is_found, f"{'found' if is_found else 'NOT FOUND'}: {name}"
        try:
            run = subprocess.run([BLOOD, "test", laws], cwd=copy, capture_output=True, text=True, timeout=120)
        except subprocess.TimeoutExpired:
            return True, f"found, it never ends: {name}"
        out = run.stdout + run.stderr
        # A copy that does not compile says nothing about the laws.
        is_found = run.returncode != 0 and "failed=0" not in out and "refused=0" in out
        return is_found, f"{'found' if is_found else 'NOT FOUND'}: {name}"


with concurrent.futures.ThreadPoolExecutor(3) as pool:
    results = list(pool.map(find, MUTANTS))
for _, line in results:
    print(line)
sys.exit(0 if all(ok for ok, _ in results) else 1)
