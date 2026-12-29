"""Breaks copies of Bloonk on purpose, one place at a time. The laws must find each break.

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
]


def find(mutant):
    name, file, right, broken, laws = mutant
    with tempfile.TemporaryDirectory() as folder:
        copy = pathlib.Path(folder) / "bloonk"
        copy.mkdir()
        for part in ("compiler", "core", "runtime"):
            shutil.copytree(ROOT / part, copy / part)
        shutil.copy(ROOT / "package.blood", copy)
        code = (copy / file).read_text()
        if code.count(right) != 1:
            return False, f"the code for this mutant changed: {name}"
        (copy / file).write_text(code.replace(right, broken))
        if file.startswith("runtime"):
            subprocess.run(["sh", "runtime/embed.sh"], cwd=copy, check=True)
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
