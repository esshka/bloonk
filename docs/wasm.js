// Runs a program from `bloonk build FILE --target wasm`, in a web page or in Node:
//   const { out, err, code } = await run(program, "text for the program")
// `program` is a `WebAssembly.Module`. A program needs only the three functions in `outside`.

export async function run(program, input = "") {
  const given = new TextEncoder().encode(input)
  const said = { 1: [], 2: [] }
  let read = 0, code = 0, memory
  // The program describes its buffers as pairs of a place and a size.
  const each = (list, count, size, move) => {
    let n = 0
    for (let i = 0; i < count; i++) {
      const view = new DataView(memory.buffer)
      n += move(new Uint8Array(memory.buffer, view.getUint32(list + i * 8, true), view.getUint32(list + i * 8 + 4, true)))
    }
    new DataView(memory.buffer).setUint32(size, n, true)
    return 0
  }
  const outside = {
    fd_read: (file, list, count, size) => each(list, count, size, (buffer) => {
      const part = given.subarray(read, read + buffer.length)
      buffer.set(part)
      read += part.length
      return part.length
    }),
    fd_write: (file, list, count, size) => each(list, count, size, (buffer) => {
      said[file].push(buffer.slice())
      return buffer.length
    }),
    proc_exit(number) { code = number; throw outside },
  }
  const { exports } = await WebAssembly.instantiate(program, { wasi_snapshot_preview1: outside })
  memory = exports.memory
  try {
    exports._start()
  } catch (error) {
    if (error !== outside) throw error
  }
  // `Blob.text()` would drop a byte order mark that the program wrote.
  const text = async (parts) => new TextDecoder("utf-8", { ignoreBOM: true }).decode(await new Blob(parts).arrayBuffer())
  return { out: await text(said[1]), err: await text(said[2]), code }
}
