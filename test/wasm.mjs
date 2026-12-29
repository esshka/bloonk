// `node test/wasm.mjs PROGRAM.wasm` runs a program of `bloonk build --target wasm`, as a normal program runs.
import { readFileSync } from "node:fs"
import { text } from "node:stream/consumers"
import { run } from "../docs/wasm.js"

const { out, err, code } = await run(await WebAssembly.compile(readFileSync(process.argv[2])), await text(process.stdin))
process.stdout.write(out)
process.stderr.write(err)
process.exitCode = code
