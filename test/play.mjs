#!/usr/bin/env node
// The REPL of the web page as a command: it reads lines, and answers as `bloonk repl` does, so that `repl.clj` can test it.
import { readFileSync } from "node:fs"
import { createInterface } from "node:readline"
import { answer } from "../docs/play.js"

const program = await WebAssembly.compile(readFileSync(new URL("../docs/play.wasm", import.meta.url)))
let session = "", values = "", line = ""
for await (const next of createInterface({ input: process.stdin })) {
  line += `${line && "\n"}${next}`
  const said = await answer(program, { session, values, line })
  if (said.is_open) continue
  // As in the other REPL, what went wrong goes to the other output.
  ;(said.is_ok ? process.stdout : process.stderr).write(said.out)
  ;({ session, values } = said)
  line = ""
}
