#!/usr/bin/env node
// The page of `bloonk dev --page`: who can see it, what it says, and how it looks in a real browser when one is here.
// Usage: node test/watch.mjs BLOONK
import assert from "node:assert"
import net from "node:net"
import http from "node:http"
import { spawn, spawnSync } from "node:child_process"
import { existsSync, mkdirSync, mkdtempSync, readFileSync, readdirSync, rmSync, writeFileSync } from "node:fs"
import { homedir, tmpdir } from "node:os"
import { join, resolve } from "node:path"

const bloonk = resolve(process.argv[2])
const folder = mkdtempSync(join(tmpdir(), "watch-"))
const sleep = (ms) => new Promise((done) => setTimeout(done, ms))
const write = (name, text) => writeFileSync(join(folder, name), text)
const ask = (code, file = "main.bloonk") => spawnSync(bloonk, ["eval", file, code, "--timeout", "300"], { cwd: folder, encoding: "utf8" })

// Waits until `test` gives something.
const until = async (what, test, seconds = 300) => {
  for (const end = Date.now() + seconds * 1000; Date.now() < end; await sleep(100)) {
    const got = await test()
    if (got) return got
  }
  throw new Error(`this did not happen: ${what}`)
}

const MAIN = `(ns shop.main (:require [shop.lib.money :as money]))
(defn share "Divides the cost.
More." [x n] (/ x n))
(defn price [item] (money/cents (:cost item)))
(deftest shares (is (= (share 4 2) 2)))
`
mkdirSync(join(folder, "lib"))
write("package.blood", 'Package { name: "shop" }\n')
write("lib/money.bloonk", '(ns shop.lib.money)\n(defn cents "Euros as cents." [x] (* 100 x))\n')
write("unused.bloonk", "(ns shop.unused)\n(defn nobody [] 1)\n")
write("main.bloonk", MAIN)

const start = async (...args) => {
  const server = { said: "" }
  server.process = spawn(bloonk, ["dev", ...args], { cwd: folder })
  for (const pipe of [server.process.stdout, server.process.stderr]) pipe.on("data", (x) => (server.said += x))
  server.ended = new Promise((done) => server.process.on("exit", done))
  await until("the file is loaded", () => server.said.includes("main.bloonk is loaded"))
  return server
}
const ports = (pid) => spawnSync("lsof", ["-nP", "-a", "-p", String(pid), "-iTCP", "-sTCP:LISTEN", "-Fn"], { encoding: "utf8" }).stdout.split("\n").filter((l) => l.startsWith("n"))

const running = []
try {
  // Without `--page`, there is one port and no word about a page.
  const plain = await start("main.bloonk")
  running.push(plain.process)
  assert.doesNotMatch(plain.said, /http/)
  if (spawnSync("lsof", ["-v"]).error === undefined) assert.equal(ports(plain.process.pid).length, 1)
  plain.process.kill()
  assert.equal(await plain.ended, 0)

  const server = await start("--page", "main.bloonk")
  running.push(server.process)
  const [, address, port, key] = server.said.match(/(http:\/\/127\.0\.0\.1:(\d+)\/([0-9a-f]{32})\/)\n/)
  if (spawnSync("lsof", ["-v"]).error === undefined) assert.ok(ports(server.process.pid).every((l) => l.startsWith("n127.0.0.1:")), "only this computer can connect")

  // request METHOD PATH HEADERS: the status, the headers and the text.
  const request = (method, path, headers = {}) => new Promise((done, fail) => {
    const r = http.request({ host: "127.0.0.1", port, method, path, headers, agent: false }, (a) => {
      let text = ""
      a.on("data", (x) => (text += x))
      a.on("end", () => done({ status: a.statusCode, headers: a.headers, text }))
    })
    r.on("error", fail)
    r.end()
  })
  const news = async (since = 0) => JSON.parse((await request("GET", `/${key}/news?since=${since}`)).text)

  const wrong = key.replace(/./, (c) => (c === "0" ? "1" : "0"))
  for (const [method, path, headers, status] of [
    ["GET", "/", {}, 403], ["GET", `/${wrong}/`, {}, 403], ["GET", `/${wrong}/news?since=0`, {}, 403], ["GET", "/favicon.ico", {}, 403], ["GET", "/main.bloonk", {}, 403], ["POST", "/", {}, 403],
    ["GET", `/${key}/`, { host: "evil.example" }, 403], ["GET", `/${key}/`, { host: `evil.example:${port}` }, 403], ["GET", `/${key}/`, { host: "127.0.0.1" }, 403],
    ["POST", `/${key}/`, {}, 405], ["HEAD", `/${key}/`, {}, 405], ["GET", `/${key}/main.bloonk`, {}, 404], ["GET", `/${key}/../main.bloonk`, {}, 404], ["GET", `/${key}/%2e%2e%2fmain.bloonk`, {}, 404],
  ]) {
    const a = await request(method, path, headers)
    assert.deepEqual([a.status, a.text], [status, ""], `${method} ${path} ${JSON.stringify(headers)}`)
  }
  const page = await request("GET", `/${key}/`, { host: `localhost:${port}`, origin: "http://evil.example" })
  assert.equal(page.status, 200)
  assert.match(page.headers["content-security-policy"], /^default-src 'none'; connect-src 'self'; img-src data:; script-src 'nonce-/)
  assert.equal(page.headers["access-control-allow-origin"], undefined)
  assert.notEqual(page.text, (await request("GET", `/${key}/`)).text, "each page has its own nonce")

  // What lives in the program.
  let now = await until("the files are there", async () => { const n = await news(); return n.live?.files.length && n })
  assert.deepEqual(now.live.files.map((f) => [f.file, f.has_repl, f.names.map((n) => [n.name, n.lists, n.doc, n.is_sent])]), [
    ["main.bloonk", true, [["share", ["[x n]"], "Divides the cost.", false], ["price", ["[item]"], "", false]]],
    ["lib/money.bloonk", false, [["cents", ["[x]"], "Euros as cents.", false]]],
  ])
  assert.deepEqual([now.questions, now.live.values, now.live.waits, now.live.tests, now.live.drafts], [[], [], [], [], []])
  assert.equal((await news(now.tick)).live, null, "only what is new comes again")

  const EVIL = '<img src=x onerror="document.title=1"><script>document.title = 2</script>'
  assert.equal(ask(`(def cart [{:name ${JSON.stringify(EVIL)} :cost 4}])`).status, 0)
  ask('(defn total "The cost of all." [items] (reduce + (map price items)))')
  ask('(defn share "A new one." [x n] (/ x n))')
  ask(`(println ${JSON.stringify(EVIL)}) (total cart)`)
  ask("(def big (vec (range 5000)))")
  ask("(vec (map (fn [n] (share 10 n)) [5 0]))")
  ask("(run-tests)")
  now = await until("the values and the tests are there", async () => { const n = await news(); return n.live?.tests.length && n.live.values.length === 2 && n })
  assert.deepEqual(now.live.files[0].names.map((n) => [n.name, n.doc, n.is_sent]), [["share", "A new one.", true], ["price", "", false], ["total", "The cost of all.", true]])
  assert.equal(now.live.values[0].text, `[{:name ${JSON.stringify(EVIL)}, :cost 4}]`)
  assert.ok(now.live.values[1].is_cut && now.live.values[1].text.length === 10000)
  assert.match(now.live.waits[0].story, /^\(vec \(map .*\n\nfailed: a number cannot be divided by zero\n[^]*at share, [^]*n = 0/)
  assert.deepEqual(now.live.tests, [{ file: "main.bloonk", passed: 1, failed: [], is_refused: false, text: "" }])
  assert.deepEqual(now.questions.map((q) => [q.n, q.who, q.file, q.end]), [1, 2, 3, 4, 5, 6, 7].map((n) => [n, "bloonk eval", "main.bloonk", n === 6 ? "bad" : "good"]))
  const printed = now.questions[3]
  assert.equal(printed.out, `${EVIL}\n`)
  assert.match(printed.value, /400$/)
  assert.ok(printed.ms > 0 && Math.abs(printed.at - Date.now()) < 600000)

  // The failure that waits goes away with its solution.
  ask("(go-on 7)")
  now = await until("nothing waits", async () => { const n = await news(); return n.live?.waits.length === 0 && n })
  // A new failure on the way has a story of its own.
  ask("(let [a (share 1 0)] (share a 0))")
  ask("(go-on 7)")
  await until("the next failure waits", async () => (await news()).live?.waits[0]?.story.includes("(/ 7 0)"))

  // The drafts of the session, and the story of a failure in a comparison.
  ask("(draft share [x n] (if (= n 0) 0 (/ x n)))")
  ask(`(draft share [x n] ${JSON.stringify(EVIL)})`)
  now = await until("the drafts are there", async () => { const n = await news(); return n.live?.drafts.length === 2 && n })
  assert.deepEqual(now.live.drafts, [
    { file: "main.bloonk", name: "share", number: 1, code: "(draft share [x n] (if (= n 0) 0 (/ x n)))" },
    { file: "main.bloonk", name: "share", number: 2, code: `(draft share [x n] ${JSON.stringify(EVIL)})` },
  ])
  assert.match(ask("(compare-drafts (share 9 0))").stdout, /^file  failed: a number cannot be divided by zero, at share, .*\n1     0\n/)
  await until("the failure of the comparison waits", async () => /^\(share 9 0\)\n\nfailed: a number cannot be divided by zero\n[^]*at share, [^]*x = 9/.test((await news()).live?.waits[0]?.story))
  ask("(drop-drafts share)")
  await until("the drafts are gone", async () => (await news()).live?.drafts.length === 0)
  ask(`(draft share [x n] ${JSON.stringify(EVIL)})`)

  // An editor asks with a message of its own.
  const editor = net.connect(Number(readFileSync(join(folder, ".nrepl-port"), "utf8")), "127.0.0.1")
  editor.on("error", () => {})
  const code = "(loop [i 0] (if (= i 2) i (recur (if (= i 1) 0 1))))"
  editor.write(`d4:code${code.length}:${code}4:file${join(folder, "main.bloonk").length}:${join(folder, "main.bloonk")}2:id1:72:op4:evale`)
  const question = await until("the question of the editor runs", async () => (await news()).questions.find((q) => q.end === "runs"))
  assert.equal(question.who, "an editor")
  const later = await until("its time grows", async () => (await news(now.tick + 100000)).questions.find((q) => q.ms > question.ms))
  assert.equal(later.code, code)
  editor.destroy()
  await until("it is stopped", async () => (await news()).questions.at(-1).end === "stopped")

  // A letter of two bytes, also before the key is known.
  for (const text of ["GET / HTTP/1.1\r\nabcd\u00e9: 1\r\n\r\n", "\u00e9\r\n\r\n", "GET /\u00e9 HTTP/1.1\r\nhost:\u00e9\r\n\r\n"]) {
    const said = await new Promise((done) => { let got = ""; net.connect(port, "127.0.0.1", function () { this.write(text) }).on("data", (x) => (got += x)).on("close", () => done(got)) })
    assert.match(said, /^HTTP\/1\.1 403 /)
  }

  // Bad visitors: one that says nothing, one that never ends, and many that never read. No question waits for them.
  const bad = []
  const visit = (text, more) => {
    const s = net.connect(port, "127.0.0.1", () => { if (text) s.write(text); if (more) s.timer = setInterval(() => s.write(more), 50) })
    s.over = new Promise((done) => s.on("close", () => { clearInterval(s.timer); done() }))
    s.on("error", () => {})
    s.pause()
    bad.push(s)
    return s
  }
  for (let i = 0; i < 40; i++) visit("")
  for (let i = 0; i < 20; i++) visit("GET / HTTP/1.1\r\n", "X: y\r\n")
  for (let i = 0; i < 20; i++) visit(`GET /${key}/news?since=0 HTTP/1.1\r\nHost: 127.0.0.1:${port}\r\n\r\n`)
  const before = Date.now()
  assert.match(ask("(share 8 2)").stdout, /^4\n/)
  assert.ok(Date.now() - before < 20000, "a question waits for the visitors of the page")
  await until("the page answers again", async () => { try { return (await request("GET", `/${key}/`)).status === 200 } catch { return false } }, 60)
  for (const s of bad) s.destroy()
  // Too much text, no text, and no HTTP.
  for (const text of [`GET /${key}/ HTTP/1.1\r\nX: ${"y".repeat(20000)}`, "\r\n\r\n", "\0\xff\r\n\r\n", "d2:op8:describee"]) {
    const s = visit(text)
    let got = ""
    s.on("data", (x) => (got += x)).resume()
    await Promise.race([s.over, sleep(5000).then(() => assert.fail("the connection stays"))])
    assert.ok(got === "" || got.startsWith("HTTP/1.1 403"), got)
  }

  // A mistake in the file: the program has the code from before, and the page says both.
  write("main.bloonk", MAIN.replace("(/ x n)", "(nope x n)"))
  await until("the mistake is there", async () => { const l = (await news()).live; return l?.files[0].is_broken && l.trouble.includes("nope") })
  write("main.bloonk", MAIN)
  now = await until("the mistake is gone", async () => { const n = await news(); return n.live?.files[0].is_broken === false && n.live.trouble === "" && n })
  assert.deepEqual(now.live.files[0].names.map((n) => [n.name, n.doc, n.is_sent]), [["share", "Divides the cost.", false], ["price", "", false], ["total", "The cost of all.", true]])

  await browse(address, EVIL, server)

  // The server ends at once, also with a visitor.
  if (server.process.exitCode === null) {
    visit("")
    await sleep(100)
    server.process.kill()
  }
  assert.equal(await Promise.race([server.ended, sleep(10000)]), 0, "the server ends well and soon")
  for (const s of bad) s.destroy()
  console.log("all good")
} finally {
  for (const p of running) p.kill("SIGKILL")
  await sleep(200)
  rmSync(folder, { recursive: true, force: true })
}

// The page in Chrome, with the protocol of its tools.
async function browse(address, evil, server) {
  const own = process.env.CHROME ? [process.env.CHROME] : []
  const cache = join(homedir(), "Library/Caches/ms-playwright")
  if (existsSync(cache)) for (const d of readdirSync(cache)) own.push(join(cache, d, "chrome-mac/headless_shell"))
  const path = [...own, "/Applications/Google Chrome.app/Contents/MacOS/Google Chrome", "/usr/bin/google-chrome", "/usr/bin/chromium"].find((p) => existsSync(p))
  if (!path) return console.log("no Chrome here, so nobody looked at the page")
  const home = join(folder, "chrome")
  const chrome = spawn(path, ["--headless=new", "--remote-debugging-port=0", `--user-data-dir=${home}`, "--no-first-run", "about:blank"], { stdio: "ignore" })
  running.push(chrome)
  const note = join(home, "DevToolsActivePort")
  const at = await until("Chrome starts", () => existsSync(note) && readFileSync(note, "utf8").split("\n")[0], 60)
  const tab = await until("Chrome has a tab", async () => (await (await fetch(`http://127.0.0.1:${at}/json`)).json()).find((t) => t.type === "page"), 60)
  const socket = new WebSocket(tab.webSocketDebuggerUrl)
  await new Promise((done) => (socket.onopen = done))
  const waits = new Map(), wrong = []
  socket.onmessage = ({ data }) => {
    const m = JSON.parse(data)
    if (m.id) waits.get(m.id)(m.result)
    if (m.method === "Runtime.exceptionThrown") wrong.push(m.params.exceptionDetails.exception?.description)
    if (m.method === "Log.entryAdded" && !m.params.entry.text.includes("ERR_CONNECTION")) wrong.push(m.params.entry.text)
    if (m.method === "Network.requestWillBeSent" && !m.params.request.url.startsWith(address) && !m.params.request.url.startsWith("data:")) wrong.push(m.params.request.url)
  }
  let count = 0
  const tell = (method, params = {}) => new Promise((done) => { waits.set(++count, done); socket.send(JSON.stringify({ id: count, method, params })) })
  const run = async (code) => (await tell("Runtime.evaluate", { expression: code, returnByValue: true, awaitPromise: true })).result.value
  for (const part of ["Runtime", "Log", "Network", "Page"]) await tell(`${part}.enable`)
  await tell("Page.navigate", { url: address })
  const shown = await until("the page shows the questions", async () => (await run("document.querySelectorAll('#questions li').length")) >= 10 && run("document.body.textContent"), 60)
  for (const text of ["share", "[x n]", "Divides the cost.", "from the REPL", "main.bloonk", "1 pass, 0 fail", "a number cannot be divided by zero", "Drafts", "(draft share [x n]", "bloonk eval", "an editor", evil]) assert.ok(shown.includes(text), `the page does not show ${text}`)
  assert.equal(await run("document.querySelectorAll('main img, main script').length"), 0, "text of the program is never HTML")
  assert.equal(await run("document.title"), "main.bloonk - Bloonk")
  // What somebody opened stays open, and the keyboard stays there.
  await run("document.querySelector('#values summary').focus(); document.querySelector('#values summary').click()")
  ask("(def more 1)")
  await until("the new value is there", () => run("document.querySelector('#values').textContent.includes('more1') || [...document.querySelectorAll('#values b')].some((b) => b.textContent === 'more')"), 60)
  assert.equal(await run("document.querySelector('#values details').open && document.activeElement === document.querySelector('#values summary')"), true, "what was open stays open")
  // On a narrow window, nothing stands over the edge.
  await tell("Emulation.setDeviceMetricsOverride", { width: 340, height: 700, deviceScaleFactor: 1, mobile: false })
  assert.ok((await run("document.documentElement.scrollWidth")) <= 340, "the page is too wide")
  assert.equal(await run("getComputedStyle(document.getElementById('gone')).display"), "none")
  server.process.kill()
  await until("the page says that the server is gone", () => run("getComputedStyle(document.getElementById('gone')).display !== 'none'"), 60)
  assert.deepEqual(wrong, [])
  socket.close()
  chrome.kill()
}
