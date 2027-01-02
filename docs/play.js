// The REPL of the page: a WebAssembly program that has a part of Bloonk in it. `compiler/play.blood` says what goes in and out.
// Each line gets a new copy of the program, so a crash cannot leave anything broken behind.
import { run } from "./wasm.js"

export const answer = async (program, asked) => {
  const { out, err, code } = await run(program, JSON.stringify(asked))
  if (code) throw new Error(err.trim() || "the program stopped: maybe this line needs more memory than the page has")
  return JSON.parse(out)
}

// As a worker, this file answers the page. The page ends the worker when a line takes too long.
if (globalThis.WorkerGlobalScope) {
  const program = WebAssembly.compileStreaming(fetch(new URL("play.wasm", import.meta.url)))
  addEventListener("message", async ({ data }) => {
    try {
      const ready = await program
      postMessage({ ready: true })
      postMessage(await answer(ready, data))
    } catch (error) {
      postMessage({ crash: String(error.message ?? error) })
    }
  })
}
