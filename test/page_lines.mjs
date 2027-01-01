#!/usr/bin/env node
// No text can break the program behind the REPL of the web page. Sends COUNT random lines to it, which are mostly wrong code,
// and asks for the names that the Tab key offers after them.
// Usage: node test/page_lines.mjs SEED COUNT
import { readFileSync } from "node:fs"
import { answer } from "../docs/play.js"

const program = await WebAssembly.compile(readFileSync(new URL("../docs/play.wasm", import.meta.url)))
const parts = ["(", "(", ")", ")", "[", "]", "{", "}", "let", "fn", "if", "loop", "recur", "x", "1", '"', "`", "~", "~@", "'", ":a", "&", "def", "defn", "defmacro", "case", "try",
  "catch", "finally", "Exception", "nil", "map", "->", "for", "{:keys [x]}", "\n", ";", "#", "(inc x)", "[x 1]", "(let [c (chan)]", "(go", "(<! c)", "(>! c 1)", "(alts! [c])", "(chan 1)", "(timeout 1)", "close!", "(f)",
  "([x] x)", "([x y] y)", "([& x] x)", "defmulti", "defmethod", "m", "letfn", "[(g [x] (f x))]", "doto", "format"]
let [seed, count] = process.argv.slice(2).map(Number)
const below = (n) => {
  seed = (seed * 1103515245 + 12345) % 2147483648
  return Math.floor(seed / 65536) % n
}
const session = "(ns user)\n(require '[clojure.core.async :refer [chan go <! >! alts! timeout close!]])\n(defn f [] 1)\n"
let wrong = 0
for (let i = 0; i < count; i++) {
  const line = Array.from({ length: 1 + below(10) }, () => parts[below(parts.length)]).join(" ")
  try {
    const said = await answer(program, { session, values: '{"x" 1}', line })
    // The next line works in each case.
    const next = await answer(program, { session: said.session, values: said.values, line: "[1 (count [1 2])]" })
    const names = await answer(program, { part: parts[below(parts.length)], session: `${session}${line}` })
    if (next.out === "[1 2]\n" && Array.isArray(names)) continue
    console.log("the line after this one is wrong:", JSON.stringify(line), next.out)
  } catch (error) {
    console.log("this line breaks the program:", JSON.stringify(line), error.message)
  }
  wrong++
}
console.log(`${count} lines, ${wrong} of them break something`)
process.exit(wrong ? 1 : 0)
