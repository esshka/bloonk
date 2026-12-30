const $$ = (query, root = document) => [...root.querySelectorAll(query)]
const words = (text) => new Set(text.split(" "))

const LANGS = {
  clj: {
    token: /(?<c>;.*)|(?<s>"(?:\\.|[^"\\])*"|(?<![\w-])-?\d+\b)|(?<p>:-|~@|[()[\]{},`~'])|(?<w>[^\s()[\]{},;"`~]+)/g,
    keywords: words("ns defn fn defmacro defservice deflayer provide defer errdefer try catch finally throw race with-timeout sandbox perform handle defenum defstruct deftype defmodel defproperty deftest let loop recur if if-let when when-let cond case doseq match and or cond start actions step never mut move :pre :post :require :as :linear :deadlock :in true false"),
  },
  blood: {
    token: /(?<s>"(?:\\.|[^"\\])*"|\b\d+\b)|(?<w>\w+)|(?<p>[^\w\s])/g,
    keywords: words("namespace pub fn requires ensures needs fails loop if else break continue match enum let mut"),
  },
}
const TYPES = words("i64 u64 str bool unit")

const plain = (html) => html.replace(/&lt;/g, "<").replace(/&gt;/g, ">").replace(/&amp;/g, "&")
const escape = (text) => text.replace(/&/g, "&amp;").replace(/</g, "&lt;").replace(/>/g, "&gt;")

function paint(html, { token, keywords }) {
  return escape(plain(html).replace(token, (text, ...rest) => {
    const { c, s, p } = rest.at(-1)
    const kind = c ? "c" : s ? "s" : p ? "p" : keywords.has(text) ? "k" : TYPES.has(text) || /^[A-Z]/.test(text) ? "t" : ""
    return kind ? `\u0001${kind}\u0002${text}\u0003` : text
  })).replace(/\u0001(.)\u0002/g, '<span class="$1">').replace(/\u0003/g, "</span>")
}

for (const pre of $$("pre[data-lang]")) {
  const map = pre.dataset.map?.split(" ")
  pre.innerHTML = pre.innerHTML.split("\n").map((line, i) => {
    const parts = line.split(/(<b>.*?<\/b>)/).map((part) => part.startsWith("<b>") ? part : paint(part, LANGS[pre.dataset.lang]))
    return `<span class="line" data-line="${map ? map[i] : i + 1}">${parts.join("")}\n</span>`
  }).join("")
}

// Point at a line, or tap it: its pair in the other language lights up too.
for (const pair of $$(".pair")) {
  const light = (event) => {
    const line = event.target.closest?.(".line")?.dataset.line
    for (const each of $$(".line", pair)) each.classList.toggle("lit", line > 0 && each.dataset.line === line)
  }
  pair.addEventListener("pointerover", light)
  pair.addEventListener("pointerleave", light)
}

// `show(i)` runs when tab `i` opens.
function tabs(list, show) {
  const all = $$("[role=tab]", list)
  const open = (i) => {
    all.forEach((tab, j) => { tab.setAttribute("aria-selected", i === j); tab.tabIndex = i === j ? 0 : -1 })
    show(i)
  }
  all.forEach((tab, i) => {
    tab.type = "button"
    tab.addEventListener("click", () => open(i))
    tab.addEventListener("keydown", ({ key }) => {
      const step = { ArrowRight: 1, ArrowLeft: -1 }[key]
      if (!step) return
      const next = (i + step + all.length) % all.length
      open(next)
      all[next].focus()
    })
  })
  open(0)
}

for (const panels of $$(".tabs + .panels")) {
  const each = [...panels.children]
  const list = panels.previousElementSibling
  each.forEach((panel, i) => {
    const tab = list.children[i]
    panel.id = `${panels.closest("section").id}-${i}`
    tab.id = `${panel.id}-tab`
    tab.setAttribute("aria-controls", panel.id)
    panel.setAttribute("role", "tabpanel")
    panel.setAttribute("aria-labelledby", tab.id)
  })
  tabs(list, (i) => each.forEach((panel, j) => panel.classList.toggle("on", i === j)))
}

for (const button of $$("[data-copy]")) {
  button.addEventListener("click", async () => {
    await navigator.clipboard.writeText(document.getElementById(button.dataset.copy).textContent)
    button.textContent = "copied"
    setTimeout(() => { button.textContent = "copy" }, 1500)
  })
}

// The airlock: the same rules as `step` and `never` in examples/airlock.bloonk.
const airlock = document.getElementById("airlock")
const verdict = document.getElementById("verdict")
const doors = $$(".door", airlock)
let interlock = true
let state = { inner: false, outer: false }

const step = (s, door) => {
  const other = door === "inner" ? "outer" : "inner"
  return interlock && s[other] ? null : { ...s, [door]: !s[door] }
}

function draw(said) {
  const bad = state.inner && state.outer
  airlock.classList.toggle("off", !interlock)
  airlock.classList.toggle("bad", bad)
  for (const door of doors) door.setAttribute("aria-pressed", state[door.dataset.door])
  const here = `${+state.inner}${+state.outer}`
  for (const dot of $$("circle", airlock)) dot.classList.toggle("here", dot.dataset.s === here)
  const open = Object.keys(state).filter((door) => state[door])
  verdict.innerHTML = said ?? (bad ? '<span class="stamp">violated</span> both doors are open. this is the state that verify finds.'
    : open.length ? `the ${open[0]} door is open.` : "both doors are shut.")
}

for (const door of doors) {
  door.addEventListener("click", () => {
    const name = door.dataset.door
    const next = step(state, name)
    if (next) {
      state = next
      return draw()
    }
    door.classList.add("no")
    door.addEventListener("animationend", () => door.classList.remove("no"), { once: true })
    draw(`not allowed: the ${name === "inner" ? "outer" : "inner"} door is open.`)
  })
}

tabs(document.getElementById("airlock-tabs"), (i) => {
  interlock = i === 0
  $$("#airlock-says .panel").forEach((panel, j) => panel.classList.toggle("on", i === j))
  state = { inner: false, outer: false }
  draw(interlock ? undefined : "the safety rule is off. both doors are shut.")
})

// The drop in the hero: a round body with a point, drawn with ( on the left and ) on the right.
// The light follows the pointer.
const canvas = document.getElementById("drop")
const pen = canvas.getContext("2d")
const WIDTH = 330, HEIGHT = 460, CELL = 10, ROW = 14, RADIUS = 150, MIDDLE = HEIGHT - RADIUS - 6

// Half of the width of the drop at the height `y`.
function reach(y) {
  const tip = MIDDLE - 6
  const touch = -RADIUS * RADIUS / tip
  if (y - MIDDLE >= touch) return Math.sqrt(Math.max(0, RADIUS ** 2 - (y - MIDDLE) ** 2))
  return (y - 6) / (tip + touch) * Math.sqrt(RADIUS ** 2 - touch ** 2)
}

function drawDrop(light) {
  const scale = window.devicePixelRatio || 1
  canvas.width = WIDTH * scale
  canvas.height = HEIGHT * scale
  pen.scale(scale, scale)
  pen.font = "700 14px OpenMono, monospace"
  pen.textAlign = "center"
  pen.textBaseline = "middle"
  for (let y = ROW / 2; y < HEIGHT; y += ROW) {
    const half = reach(y)
    for (let x = CELL; x < WIDTH; x += CELL) {
      const side = (x - WIDTH / 2) / half
      if (!(Math.abs(side) < 1)) continue
      const ny = Math.max(-RADIUS / (MIDDLE - 6), (y - MIDDLE) / RADIUS)
      const nx = side * Math.sqrt(1 - ny * ny)
      const nz = Math.sqrt(Math.max(0, 1 - nx * nx - ny * ny))
      const shine = Math.max(0, nx * light[0] + ny * light[1] + nz * light[2])
      const glint = Math.max(0, (shine - .975) / .025) * Math.min(1, y / MIDDLE) ** 3
      pen.fillStyle = `hsl(351 ${72 + 14 * shine}% ${10 + 40 * shine ** 1.8 + 42 * glint}%)`
      pen.fillText(side < 0 ? "(" : ")", x, y)
    }
  }
}

const lightAt = (x, y) => {
  const size = Math.hypot(x, y, 1)
  return [x / size, y / size, 1 / size]
}
document.fonts.load("700 14px OpenMono").finally(() => drawDrop(lightAt(-.5, -.3)))
document.querySelector(".hero").addEventListener("pointermove", ({ clientX, clientY }) => {
  const box = canvas.getBoundingClientRect()
  if (!box.width) return
  requestAnimationFrame(() => drawDrop(lightAt((clientX - box.left - WIDTH / 2) / 400, (clientY - box.top - MIDDLE) / 400)))
})
