// The live REPL. `play.js` answers a line, in a worker, so that a slow line never stops the page.
const LONGEST = 5000

const log = document.getElementById("log")
const ask = document.getElementById("ask")
const line = document.getElementById("line")
const history = []
let past = 0
let session = "", values = ""
let worker
let waits = Promise.resolve()

const start = () => worker ??= new Worker(new URL("play.js", import.meta.url), { type: "module" })

function show(text, kind) {
  const part = document.createElement("span")
  if (kind === "code") part.innerHTML = paint(escape(text), LANGS.clj)
  else part.textContent = text
  if (kind === "bad") part.className = "bad"
  log.append(part)
  log.scrollTop = log.scrollHeight
}

// The answer for `text`, or a crash when it takes too long.
const answer = (text) => new Promise((done) => {
  const own = start()
  const end = (said) => {
    clearTimeout(limit)
    own.onmessage = own.onerror = null
    done(said)
  }
  const give_up = (crash) => {
    own.terminate()
    worker = undefined
    end({ crash })
  }
  // The first line also loads the program, so the time starts with its first word.
  let limit
  own.onmessage = ({ data }) => {
    if (data.ready) limit = setTimeout(() => give_up(`this line needs more than ${LONGEST / 1000} seconds`), LONGEST)
    // Each browser has its own size of stack, and its own words for the end of it.
    else if (data.crash) give_up(/call stack|recursion/.test(data.crash) ? "the calls go too deep for this browser: use `loop`" : data.crash)
    else end(data)
  }
  own.onerror = () => give_up("the program did not load")
  own.postMessage({ session, values, line: text })
})

async function run(text) {
  if (!text.trim()) return
  const said = await answer(text)
  if (said.is_open) return true
  show("user=> ")
  show(`${text}\n`, "code")
  if (said.crash) return show(`${said.crash}\nthe line stopped. your functions and values are still here.\n`, "bad")
  show(said.out, said.is_ok ? "" : "bad")
  ;({ session, values } = said)
}

// One line after another, also when somebody clicks fast.
function send(text) {
  waits = waits.then(async () => {
    if (await run(text)) {
      line.setRangeText("\n", line.selectionStart, line.selectionEnd, "end")
      return
    }
    if (line.value === text) line.value = ""
    if (text.trim() && history.at(-1) !== text) history.push(text)
    past = history.length
  })
}

ask.addEventListener("submit", (event) => { event.preventDefault(); send(line.value) })
line.addEventListener("focus", start, { once: true })
line.addEventListener("keydown", (event) => {
  if (event.key === "Enter" && !event.shiftKey && !event.isComposing) {
    event.preventDefault()
    send(line.value)
  }
  const step = { ArrowUp: -1, ArrowDown: 1 }[event.key]
  if (!step || line.value.includes("\n") || !(past + step >= 0 && past + step <= history.length)) return
  event.preventDefault()
  past += step
  line.value = history[past] ?? ""
})
for (const button of document.querySelectorAll(".lines button")) {
  button.addEventListener("click", () => send(button.textContent))
}
