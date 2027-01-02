#!/usr/bin/env node
// The page and its worker when something goes wrong: `docs/repl.js` with a page and workers that this file makes.
// Usage: node test/page.mjs
import assert from "node:assert"
import { run } from "../docs/wasm.js"
import { answer } from "../docs/play.js"

const later = (time = 0) => new Promise((done) => setTimeout(done, time))

// A program that does one thing and ends: `write` puts these bytes out, and `exit` ends with this code.
const program = (write, exit) => {
  const text = (s) => [s.length, ...Buffer.from(s)]
  const part = (id, bytes) => [id, bytes.length, ...bytes]
  const wasi = text("wasi_snapshot_preview1")
  const code = [0, 0x41, 1, 0x41, 0, 0x41, 1, 0x41, 8, 0x10, 0, 0x1a, 0x41, exit, 0x10, 1, 0x0b]
  return new WebAssembly.Module(Uint8Array.from([
    0, 0x61, 0x73, 0x6d, 1, 0, 0, 0,
    ...part(1, [3, 0x60, 4, 0x7f, 0x7f, 0x7f, 0x7f, 1, 0x7f, 0x60, 1, 0x7f, 0, 0x60, 0, 0]),
    ...part(2, [2, ...wasi, ...text("fd_write"), 0, 0, ...wasi, ...text("proc_exit"), 0, 1]),
    ...part(3, [1, 2]), ...part(5, [1, 0, 1]),
    ...part(7, [2, ...text("memory"), 2, 0, ...text("_start"), 0, 2]),
    ...part(10, [1, code.length, ...code]),
    ...part(11, [1, 0, 0x41, 0, 0x0b, 16 + write.length, 16, 0, 0, 0, write.length, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, ...write]),
  ]))
}
assert.equal((await run(program([0xef, 0xbb, 0xbf, 0x61], 0))).out, "\ufeffa")
await assert.rejects(answer(program([], 101), {}), /the program stopped/)

// The parts of the page that `repl.js` needs.
const part = () => ({ value: "", selectionStart: 0, on: {}, shown: "", addEventListener(name, f) { this.on[name] = f }, append(x) { this.shown += x.textContent }, setRangeText() {} })
const parts = { log: part(), ask: part(), line: part() }
const workers = []
globalThis.document = { getElementById: (name) => parts[name], querySelectorAll: () => [], createElement: () => ({ set innerHTML(x) { this.textContent = x } }) }
Object.assign(globalThis, { paint: (x) => x, escape: (x) => x, LANGS: {} })
globalThis.Worker = class {
  constructor() { workers.push(this) }
  terminate() { this.is_dead = true }
  postMessage(asked) { this.asked = asked }
}
await import("../docs/repl.js")
const send = (text) => {
  parts.line.value = text
  parts.ask.on.submit({ preventDefault() {} })
  return later()
}

// The load fails when only the focus asked for it.
parts.line.on.focus()
workers[0].onerror?.({})
await send("1")
assert.equal(workers.length, 2, "the next line makes a new worker")
workers[1].onmessage({ data: { ready: true } })
workers[1].onmessage({ data: { session: "", values: "", out: "one\n", is_ok: true } })
await later()
assert.match(parts.log.shown, /one/)

// After a Tab without an answer, the next line still has one.
parts.line.value = "ma"
parts.line.selectionStart = 2
parts.line.on.keydown({ key: "Tab", preventDefault() {} })
await later()
workers[1].onerror({})
await later()
await send("3")
assert.equal(workers.length, 3, "a line after a Tab without an answer")
workers[2].onmessage({ data: { ready: true } })
workers[2].onmessage({ data: { session: "", values: "", out: "three\n", is_ok: true } })
await later()
assert.match(parts.log.shown, /three/)

// The load never ends.
const time = globalThis.setTimeout
globalThis.setTimeout = (f, ms) => time(f, ms / 1000)
await send("2")
await later(100_000)
globalThis.setTimeout = time
assert.match(parts.log.shown, /the program did not load/)
assert(workers[2].is_dead)
console.log("ok")
process.exit(0)
