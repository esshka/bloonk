// The skills in `plugin/` must say what is true now: each example runs, and each habit from Clojure in the table is still refused.
// Usage: node test/skills.mjs BLOONK
import { execFile, spawn } from "node:child_process"
import { mkdtempSync, mkdirSync, readFileSync, readdirSync, writeFileSync, appendFileSync, copyFileSync, symlinkSync, rmSync, existsSync } from "node:fs"
import { tmpdir } from "node:os"
import { join, resolve } from "node:path"

const bloonk = resolve(process.argv[2])
const skills = "plugin/skills"
const folder = mkdtempSync(join(tmpdir(), "bloonk-skills-"))
const bin = mkdtempSync(join(tmpdir(), "bloonk-bin-"))
symlinkSync(bloonk, join(bin, "bloonk"))
let problems = 0
const wrong = (what, more = "") => { problems += 1; console.log(`WRONG: ${what}\n${more}`) }
const read = name => readFileSync(join(skills, name, "SKILL.md"), "utf8")
const blocks = (text, kind) => [...text.matchAll(/^```(\w+)\n([\s\S]*?)^```$/gm)].map(([, k, code]) => ({ kind: k, code })).filter(b => kind.includes(b.kind))

// The exit code, and all that a command says.
const run = (command, args, options = {}) => new Promise(done =>
  execFile(command, args, options, (error, out, err) => done({ code: error ? error.code : 0, said: out + err })))

function project(name, needsVerify = false) {
  const path = join(folder, name)
  mkdirSync(path)
  if (needsVerify) for (const f of ["package.blood", "package.lock"]) copyFileSync(join("examples", f), join(path, f))
  else writeFileSync(join(path, "package.blood"), 'Package { name: "app" }\n')
  return path
}

// 1. The names, and the version of the plugin.
const names = readdirSync(skills)
for (const name of names) {
  const [, head] = read(name).split("---\n")
  const description = JSON.parse(head.match(/^description: (.*)$/m)[1])
  if (!head.includes(`name: ${name}\n`)) wrong(`the name of ${name}`)
  if (description.length > 1024) wrong(`the description of ${name} is too long`)
}
const version = JSON.parse(readFileSync("plugin/.claude-plugin/plugin.json")).version
if (!readFileSync("package.blood", "utf8").includes(`version: "${version}"`)) wrong(`plugin.json has version ${version}, and package.blood another one`)

// 2. Each whole file in a skill passes its tests.
const files = names.flatMap(name => blocks(read(name), ["clojure"]).filter(b => b.code.startsWith("(ns ")).map((b, i) => ({ name: `${name}-${i}`, code: b.code })))
async function file({ name, code }) {
  const path = project(name, /\(def(model|property)/.test(code))
  writeFileSync(join(path, "main.bloonk"), code)
  const { code: exit, said } = await run(bloonk, ["test", "main.bloonk"], { cwd: path })
  if (exit !== 0) wrong(`the file ${name}`, said)
}

// 3. A live program for each skill with commands: what stands after `#` is in the answer.
async function live(name, more) {
  const path = project(name)
  const options = { cwd: path, env: { ...process.env, PATH: `${bin}:${process.env.PATH}` } }
  writeFileSync(join(path, "main.bloonk"), "(ns app.main (:require [clojure.string :as str]))\n")
  const server = spawn(bloonk, ["dev", "main.bloonk"], { cwd: path, stdio: "ignore" })
  while (!existsSync(join(path, ".nrepl-port"))) await new Promise(r => setTimeout(r, 50))
  const ask = code => run(bloonk, ["eval", "main.bloonk", code], options)
  await more({ path, options, ask })
  server.kill()
  await new Promise(r => server.on("exit", r))
}

const loop = async ({ path, options, ask }) => {
  for (const { kind, code } of blocks(read("bloonk-repl-driven-dev"), ["clojure", "sh"])) {
    if (code.includes('"look"')) {
      await ask(code)
      const { said } = await ask("(total (first orders))")
      if (!said.includes("failed: look {:sums [600], :order")) wrong("the locals of a function", said)
    } else if (kind === "clojure") appendFileSync(join(path, "main.bloonk"), `\n${code}`)
    else await commands(code, options)
  }
  const { code, said } = await run(bloonk, ["test", "main.bloonk"], options)
  if (code !== 0) wrong("the test at the end of the loop", said)
}

async function commands(code, options) {
  const lines = code.includes("<<") ? [code] : code.trim().split("\n")
  for (const line of lines) {
    const [, command, want] = line.match(/^([\s\S]*?)(?:\s+# (.*))?$/)
    const { code: exit, said } = await run("sh", ["-c", command], options)
    // An example that must fail says so after its `#`.
    if (want ? !said.includes(want) : exit !== 0 || /rejected|failed|bloonk:/.test(said)) wrong(line, said)
  }
}

const refused = String.raw`(defn- f [x] x)
(defonce a 1)
(declare f)
(prn 1)
(printf "%d" 1)
(atom 0)
(with-redefs [] 1)
(binding [] 1)
(volatile! 1)
(first "abc")
(seq "abc")
(re-find #"a" "a")
(re-seq #"a" "a")
(re-matches #"a" "a")
(str/split "ab" #"(a)")
(require '[clojure.zip :as zip])
(require '[clojure.data.json :as json])
(require '[clojure.java.io :as io])
(require '[clojure.test :as t])
(run! clojure.pprint/pprint [1])
(slurp "main.bloonk")
(spit "a.txt" "a")
(rand-int 5)
(System/currentTimeMillis)
(.toUpperCase "a")
(reify Object)
(proxy [Object] [])
(run! println [1])
(/ 7 2)`.split("\n")

const works = [
  ['(into [] (comp (map (fn [p] (std.sys.Fs/read_text p))) (map count) (map pos?) (take 1)) ["main.bloonk" "none"])', "[true]"], ["(transduce (map inc) + 0 [1 2])", "5"], ["[(into [] (halt-when neg?) [1 -2 3]) (sequence (halt-when neg?) [1 -2 3])]", "[-2 (1)]"],
  ['(->> [1 2] (map inc) (reduce + 0))', "5"], ['(for [x (take-while (fn [x] (< x 2)) [1 2])] x)', "[1]"], ['(first (for [x [1 2] y (range) :while (< y 9)] [x y]))', "[1 0]"], ['(str/split "abc" #"")', '["a" "b" "c"]'],
  ['(let [a #{1 2} b #{2 3}] [(into a b) (set (filter a b)) (set (remove b a))])', "[#{1 2 3} #{2} #{1}]"], ["(clojure.set/union #{1} #{2})", "#{1 2}"], ["(doseq [x [1]] (clojure.pprint/pprint x))", "1"], ['(count (std.sys.Fs/read_text "main.bloonk"))', ""],
  ['(count (std.sys.Random/bytes 2))', "2"], ['(> (std.sys.Clock/now) 0)', "true"], ["[(quot 7 2) (/ 7.0 2)]", "[3 3.5]"], ["(conj (map inc [1 2]) 9)", "[2 3 9]"],
  ['(println (pr-str "a"))', '"a"'],
  ['(for [[k v] (seq {"a" 1 "b" 9}) :when (< v 5)] k)', '["a"]'], ['(for [[k v] {:a 1}] k)', "[:a]"], ['(for [[k v] {"a" 1}] k)', '["a"]'], ['[(parse-long "7") (parse-long "x")]', "[7 nil]"], ["[#{3 1 2} (sort #{3 1 2})]", "[#{3 1 2} [1 2 3]]"],
  ['(map (fn [s] (and (not= s "") (= "" (str/replace s #"^[a-z]+$" "")))) ["ab" "a1" ""])', "[true false false]"],
]

const table = async ({ path, options, ask }) => {
  for (const code of refused) { const { code: exit, said } = await ask(code); if (exit !== 1) wrong(`this works now, so change the table: ${code}`, said) }
  for (const [code, want] of works) { const { code: exit, said } = await ask(code); if (exit !== 0 || !said.includes(want)) wrong(code, said) }
  for (const { code } of blocks(read("bloonk-language"), ["sh"])) await commands(code, options)
  writeFileSync(join(path, "constant.bloonk"), "(ns app.constant)\n(def limit 10)\n")
  if ((await run(bloonk, ["check", "constant.bloonk"], { cwd: path })).code !== 1) wrong("a `def` in a file works now, so change the skills")
}

await Promise.all([...files.map(file), live("loop", loop), live("table", table)])
rmSync(bin, { recursive: true })
if (problems === 0) rmSync(folder, { recursive: true })
console.log(problems === 0 ? `all good: ${files.length} files, ${refused.length + works.length} lines` : `${problems} WRONG, see ${folder}`)
process.exit(problems === 0 ? 0 : 1)
