# Bloonk guide

Every form that Bloonk knows, and every place where it is not like Clojure.
To install it, see the [README](README.md).

## Commands

| Command | What it does |
|---|---|
| `bloonk check FILE.bloonk` | checks the file, and runs nothing |
| `bloonk test FILE.bloonk` | runs its tests, properties and models |
| `bloonk run FILE.bloonk [-- ARGS...]` | runs its `main` |
| `bloonk build FILE.bloonk [-o OUT]` | makes a program |
| `bloonk repl [FILE.bloonk]` | runs code line by line |
| `bloonk nrepl` | runs code from your [editor](#editors) |
| `bloonk dev FILE.bloonk` | keeps your program alive, and takes each change of the files, see [A live program](#a-live-program) |
| `bloonk dev --page FILE.bloonk` | the same, with [a page for people](#a-page-to-watch) in your browser |
| `bloonk eval FILE.bloonk [CODE]` | runs code in the live program |
| `bloonk build FILE.bloonk --target wasm` | makes a program for [WebAssembly](#webassembly) |

Each command writes `FILE.blood` next to your file, then runs `blood` on it. When your code has a mistake, the last good `FILE.blood` stays.
It never overwrites a Blood file that it did not make. Errors show the line of the `.bloonk` file.

Commands on the same package wait for each other, so an editor and a terminal can both use it.

Your folder needs a `package.blood`. One line is enough: `Package { name: "app" }`.

## The REPL

```text
$ bloonk repl main.bloonk
app.main=> (def ann :- User (User {:name "Ann" :age 41}))
#'app.main/ann
app.main=> (defn six [] 6)
#'app.main/six
app.main=> :reload
main.bloonk is loaded
```

- `bloonk repl FILE.bloonk` starts with all functions, types and macros of the file. With no file, it starts empty.
- `(def x value)` keeps a value until you leave. `(def x :- User value)` keeps its type too. `def` works only in a REPL.
- A new `defn` takes the place of the old one, and all other functions use the new one at once.
- `:reload` reads your file again after a change. Your values stay. Changes in other files count at once.
- `(require '[app.tools :as t])` works as in Clojure.
- A line gets files, the clock, threads, and each service with a `:default` by itself.
- `Ctrl-C` stops the code that runs. At the prompt, it removes the code that is not complete. `:quit` or `Ctrl-D` ends the REPL.

**When the program stops**, such as with a number that is too big, the REPL starts again by itself. Your functions and values are still there, because each `def` is saved.

How it works: a simple line, such as `(older ann)` or `(map six [1 2])`, runs at once, with functions that are loaded already. Each other line becomes a small library: Blood checks and compiles it, and a running program loads it. That takes about half a second. The start takes a few seconds.

- A line is simple when it has only values, `if`, `do`, functions of Clojure such as `+` and `count`, and your own functions on plain data.
- These need the compiler: `let`, `fn`, macros, names such as `t/trim`, functions with `:needs`, `:fails` or `:types`, a new name for `def`, and the first line after a change of your code.
- A simple line works on plain data, so wrong data is a failure when it runs. A compiled line with types can be refused before it runs.

**Ask what a name does** with `(doc name)`. It knows your functions, the names of Clojure with its [libraries](#other-libraries-of-clojure), the names of Bloonk, and the code of Blood:

```text
app.main=> (doc reduce)
clojure.core/reduce
([f xs])
([f start xs])
  Goes through the items and keeps one value: `f` gets the value so far and the next item, and gives the new value. `reduced` ends it early.
  (reduce + 0 [1 2 3]) => 6
nil
app.main=> (apropos "sort")
(clojure.core/sort clojure.core/sort-by)
```

| Line | Answer |
|---|---|
| `(doc f)`, `(doc t/half)`, `(doc clojure.set/union)`, `(doc std.sys.Fs/read_text)` | the parameters with their types, the text, and an example or the place |
| `(apropos "sort")` | all names with this text in them |
| `(find-doc "lazy")` | the `doc` of each name that has this text in its name or its description |
| `(dir t)`, `(dir clojure.set)` | the names in a namespace |
| `(source f)` | the code of your function. For a function of a protocol or a trait, the `defprotocol` or `deftrait` |
| `(callers f)` | each use of your function, in all files of the package. For a Blood file, each line with its full name. For a `defmulti` or a function of a protocol, its methods too |

```text
app.main=> (callers price)
main.bloonk:7  report  (map price items)
main.bloonk:19  prices  (price {:total 6 :count 2})
```

These lines need no compiler, so they answer at once. Only names of Blood take some tenths of a second. When you have a function `dir` of your own, `(dir x)` calls it.

In a terminal on macOS, and on the website, the Tab key completes a name: `(map-` becomes `(map-indexed`, and `m-i` is short for it. With more than one name, it shows all of them.

Limits:

- `def` keeps plain data and types with `{:derive [Data]}`. For a function, write `defn`, or `(def f (fn [x] ..))`.
- Blood checks all code together. If a new `defn` takes other parameters, give the functions that call it in the same line: `(defn f [a b] ..) (defn g [] (f 1 2))`.
- There is no `*1` and no atom outside a layer yet. `(run-tests)` works in [a live program](#a-live-program) and in editors.
- Code in C of your own package cannot run in a REPL yet.

### Why did it fail?

After a failure, you see the call that failed, and the way to it:

```text
app.main=> (vec (report [{:total 10 :count 2} {:total 5 :count 0}]))
failed: a number cannot be divided by zero
  (/ (:total item) (:count item)) is (/ 5 0)
  at price, main.bloonk:4
      item = {:total 5, :count 0}
  at map, item 2 of 2
  at report, main.bloonk:7
      items = [{:total 10, :count 2} {:total 5, :count 0}]
  at repl:1
```

`is` stands between the code and its values. Under each function are its parameters and locals. `bloonk test` shows the same for a test that failed in the code that it calls. When the program stops, for example because of a `:pre`, you see which rule was false.

How it works: your code runs almost as fast as before, and only a failure costs more. Then Bloonk runs the same line once more, step by step, in a small machine that keeps all values. This second run changes nothing outside:

- It does not read a file again, and it does not call a service again. In the REPL, your program writes down each question to the world outside, and the answer: from a file, a service, a function of Blood, and each function of yours that needs more than plain data. The second run gets the same answers. So you see the real failure, also when the file is not there any more.
- An answer that is no plain data, such as an open file, is not known. Then the second run ends at this call, and says `needs more than plain data`: the failure is in this call, or it comes after it. The same happens after 20 000 questions or 8 MB of text, and in `bloonk test`, where the program writes down nothing.
- When the second run ends in another way than your program did, you see only the message. A wrong story is worse than none. This happens with numbers of types such as `u8`, which have limits that the machine does not know.
- A long calculation, or one with much data, has no story.

### Ask at the failure, and go on

After a failure with such a story, your program waits at the call that failed. You can ask there, repair the code, and go on from the same place:

```text
app.main=> (at price (keys item))
[:total :count]
app.main=> (at report (count items))
2
```

`(at price CODE)` runs the code inside of the call of `price`, and sees its parameters and locals. Take any name after `at` in the story, `fn` for a function with no name, or `repl` for the line itself. `(at price)` gives all names there with their full values. The code calls the newest functions, so you can try a repaired one with the data of the failure.

There are two ways to go on:

- **`(go-on)` after a change of the code.** The call of the function that you changed starts again with the same parameters, and all other calls go on where they are, with the values that they have:

  ```text
  app.main=> (go-on)
  `price` starts again
  [5 0]
  ```

- **`(go-on VALUE)` with no change.** The value stands for the call that failed: `(go-on 0)` goes on as if `(/ 5 0)` was 0. So you see what comes after a failure before you repair it. The value can use the names there: `(go-on (:total item))`.

After the next failure, the program waits there. When the line comes to its end, you get its value. A `(def x ..)` gets the value too, and then the forms after it run.

- When you change more than one function on the way, the outermost one starts again. When you change a function that was over before the failure, the call that needs it starts again. `(go-on)` always says which call that is.
- **What ran before the failure keeps its old values.** When you want to know what the new code does with all of the data, ask your line again.
- **Your program remembers what it got from outside.** When a call starts again, it gets the same answers from files and services in the same order, and nobody reads or writes anything. An atom in a layer does not count twice. An answer of your own code counts only while this code, and all code that it uses, is as it was.
- A new question to the world outside has no answer yet, such as another file or a file to write after the failure. Then the program waits before this call. Get the value with a line of its own, `(def text (std.sys.Fs/read_text "orders.edn"))`, and write `(go-on text)`. Code after `at` and `go-on` has only plain data too.
- When the data in a file was wrong, and not the code, repair the file and ask your line again. `(go-on)` would get the old text.
- The program waits until the next failure, also when you ask other lines or save a file. It needs no memory: Bloonk keeps the line and its data, and does the same steps again for each question. The line and the answers from outside are in the folder `.blood` of your package until then, or until the REPL ends. Only you can read them there.
- A `go` cannot start again. It can go on with a value.
- When your code has a function `at` or `go-on` of its own, that one wins.

### Try versions of a function on live data

You can have more than one idea for a function. Keep each one as a draft, and look at all of them on the same data, before you change the file:

```text
app.main=> (draft price [item] (if (= 0 (:count item)) 0 (/ (:total item) (:count item))))
draft 1 of price
app.main=> (draft price [item] (/ (:total item) (max 1 (:count item))))
draft 2 of price
app.main=> (compare-drafts (report [{:total 10 :count 2} {:total 5 :count 0}]))
file  failed: a number cannot be divided by zero, at price, main.bloonk:4
1     [5 0]
2     [5 5]
app.main=> (keep-draft price 1)
draft 1 of price is in main.bloonk
```

- `(draft price [item] ..)` is written as a `defn`, also with types, a text, or several lists of parameters. Blood checks it, but `price` stays as it is, and no file changes. It must be a `defn` of this file.
- `(compare-drafts CODE)` runs the code once with the functions that the program has now, in the line `file`, and once with each draft of each function that the code can reach. One line shows one value, or the failure with its place. When two functions have drafts, the lines have their names: `price 1`. Each draft runs alone, and not together with a draft of another function.
- **After a failure, `(compare-drafts)` takes the line that failed.** So you repair a function on the data of the failure. The line does not run again.
- **A draft never touches the world outside.** Only the code of the file reads and writes. Your program remembers what it got, and each draft gets the same answers, also the same time and the same random numbers. What a draft prints does not show.
- When a draft asks something that the program did not ask, it ends there: `stops at a new question: (std.sys.Fs/read_text "b.txt")`. This is also what you see for a write with another text, for what comes after the failure of the file, and for a question that comes after a write or another call that the draft leaves out: this one could change the answer. It can leave out what only reads. A function that needs more than plain data, such as one with a `defer` or an open file, and each function of a trait, is one question as a whole. Code with a `sandbox` needs the compiler, so a draft says `cannot run here` there.
- A draft runs step by step, as the story of a failure does. It ends after 10,000,000 steps with no answer. A typed parameter, result, local or field takes the same data as in your program, but in the middle of a calculation a draft does not know the limits of numbers such as `u8`.
- `(drafts)` shows all drafts with their code, and `(drop-drafts price)` forgets the ones of `price`. All of them are gone when the REPL ends.
- `(keep-draft price 1)` writes the draft in place of the `defn` in the file. All around it stays as it is, and so does the text that says what the function does, if the draft has none of its own. Comments inside of the old `defn` go away with it. Then the drafts of `price` are gone, and after a failure you can write `(go-on)`.
- It changes nothing when the `defn` in the file is not the one from before the draft any more, when Blood refuses the new file, or when the file is read-only. The file is a new one with the same rights after that, so a hard link with another name keeps the old text.
- When your code has a function with one of these names, that one wins.

## A live program

`bloonk dev` keeps your program alive while you change its files, and `bloonk eval` asks it from another terminal:

```text
$ bloonk dev main.bloonk                       $ bloonk eval main.bloonk '(older ann)'
nREPL server started on port 50123 ..          {:name "Ann", :age 42}
main.bloonk is loaded
```

- After you save a file, the server compiles it before you ask. So the answer to a call takes about 0.02 seconds, and to all other code about half a second.
- **An answer never comes from old code.** Each question first looks at the files. When your file has a mistake, you get the mistake, and the code does not run.
- Your `def` values stay after a change, and after a crash. A `defn` that you send hides the one of the file, until you save the file again.
- `bloonk eval main.bloonk` with no code takes it from the input, so a script or `<<'END'` can send many lines.
- The values go to the output, and the mistakes to the error output. The exit code is 0, or 1 when the code failed, 2 when no server runs, and 3 when the code took too long.
- Code can run for 60 seconds, or `--timeout 5`. `Ctrl-C` stops it too.
- It is the same server as `bloonk nrepl`, so your [editor](#editors) can connect to it at the same time. All [rules of the REPL](#the-repl) count here.
- **Your tests run by themselves.** After you save a file, the server runs the tests that need the changed code, in all files. The next answer says when a test fails, and when it passes again. `bloonk eval main.bloonk '(run-tests)'` shows the result of a file: `{:pass 3, :fail 0}`, or each failed test with its reason and the exit code 1.
- A question does not wait for these tests: it stops them, and they start again after the answer. So a test should not change real files. Give it a fake layer, such as `std.sys.MemFs`.
- After a failure, the program waits: [ask there, repair the code, and go on](#ask-at-the-failure-and-go-on). You can also [try versions of a function](#try-versions-of-a-function-on-live-data) on its data.
- Only the file that you name is ready before you ask. Another one, `bloonk eval lib/tools.bloonk '(f 1)'`, starts with its first question.

This is also how a coding agent can work with Bloonk. The [plugin](README.md#for-coding-agents) for Claude Code and Codex teaches it.

### A page to watch

With `--page`, the server also has a web page on this computer. It is for people: you see what lives in the program, and what an agent does now.

```text
$ bloonk dev --page main.bloonk
nREPL server started on port 50123 ..
The page of this server, only for this computer: http://127.0.0.1:50124/5f0c..e1/
```

Open the address in your browser. The page shows:

- the files that are loaded, with their functions: the name, the parameters and the first line of the text. `from the REPL` means that somebody sent this function, and it is not in the file,
- the `def` values: a short text, and more after a click,
- the failure that waits, with its [story](#ask-at-the-failure-and-go-on), and the last result of the tests,
- the last 200 questions: who asked (`bloonk eval`, or an editor), the code, the output and the time. The one that runs now is at the top.

It gets new data once in a second, and says when the server is gone. When a file has a mistake, the page shows the mistake, and the functions that the program still has.

- **Nobody can run code from the page**, or change something. It also gives no files.
- The address has a secret key, and each start makes a new one. Without the key, nobody gets an answer, and only programs on this computer can ask. Somebody with the address sees your values, so do not share it.
- Very long texts are cut: of an output, the page has the start and the end.
- A bad visitor cannot stop a question: the page has a port and tasks of its own. Without `--page`, this port does not open.

## Editors

```text
$ cd my-project
$ bloonk nrepl
nREPL server started on port 50123 on host localhost - nrepl://localhost:50123
```

`bloonk nrepl` is a server for editors that know [nREPL](https://nrepl.org). Start it in the folder of your project. The port is also in the file `.nrepl-port`, where editors look for it. `bloonk dev` writes this file into the folder with the `package.blood` of your file. When a server runs there already, a second one does not start. `Ctrl-C` ends the server.

In VS Code with [Calva](https://calva.io):

1. Put `"files.associations": {"*.bloonk": "clojure"}` into your settings.
2. Run the command `Calva: Connect to a Running REPL Server in the Project`, and pick `generic`.
3. Open a `.bloonk` file, and run its code as in Clojure.

All code for the [REPL](#the-repl) works here too. These things are special:

- Each file has a REPL of its own. It starts with the first code that you run from the file, which takes a few seconds. All functions of the file are there at once.
- A `def` is only in the REPL of its file. A saved `defn` is there for the other files too.
- When you load a file, the server takes the text from the editor, also when it is not saved.
- A mistake shows the line and the column in your file.
- You can stop a line that does not end. The server runs one line at a time, for all files and editors together.
- After a failure, the rest of the text does not run. Clojure goes on with the next form.
- A program that reads its input finds nothing there.
- Only programs on your computer can connect. Each of them can run code with your rights, as with all nREPL servers.

**Names and documentation.** The server completes names, shows what a function takes and does, and knows where it is. It reads the text of your files for that, so it answers at once, also while your code runs, and also when a file has a mistake.

- It knows the names of your files, of Clojure and of Bloonk, the names of a library after an alias such as `set/` or from a `:refer`, the names of Blood after one such as `fs/`, your keywords, also as `::circle` and `::s/circle`, and the `let` names and parameters around the cursor.
- What you defined in the REPL is there too, and a text that you loaded and did not save.
- The files of another package are there after you loaded one of them, or ran code from it.
- A name of Clojure has a short text and an example. It has no place to jump to.
- A function that a macro makes is not there, because the text of the file does not have it.

| Editor | How |
|---|---|
| VS Code with Calva | as above. Completion, the text under the mouse, and the parameters while you write. It can jump to a function in another file |
| Vim with [fireplace](https://github.com/tpope/vim-fireplace) | put `autocmd BufRead,BufNewFile *.bloonk set ft=clojure` into your `.vimrc`. `Ctrl-X Ctrl-O` completes, `K` shows the text, and `[Ctrl-D` jumps. `K` runs `(doc name)` in the REPL of the file, so it waits for code that runs, and it needs a file with no mistake |
| Emacs with CIDER, Neovim with Conjure | should work: the server answers the messages that they send, but nobody tried it yet. Conjure runs `(doc name)` as Vim does |

## WebAssembly

`bloonk build hello.bloonk --target wasm` makes `hello.wasm`, which runs in a web page or in Node. The file [`wasm.js`](docs/wasm.js) of the website runs it:

```js
import { run } from "./wasm.js"

const program = await WebAssembly.compileStreaming(fetch("hello.wasm"))
const { out, err, code } = await run(program, "text for the program")
```

- The program has text in and out. It has no files, no network, no other programs, no random numbers and no arguments.
- There is only one thread. `pmap` and `pvalues` run their steps one after another. `race` and `with-timeout` are refused.
- [Channels](#channels) and `go` work. The tasks take turns: when one waits, another one goes on.
- There is no clock for them. When all tasks wait, the time jumps to the end of the next timer. So `(<! (timeout 5000))` ends at once, but all timers still end in the right order.
- A function that waits runs as steps, and not as Blood code. This is slower, so put long calculations into functions with no channel. A call of a function with `{:needs [std.tasks.Tasks]}` counts as a wait too. Such a function cannot have `(mut x)`, `:pre`, `:post`, a ref, a `provide` around a wait, or a `catch` for one type of failure. Bloonk tells you when you need a function of its own for this.
- It needs `wasm-ld`: `brew install lld`, or a new Rust, which has one too.

The [website](https://esshka.github.io/bloonk/#repl) has a REPL that works like this. It has no compiler, so it runs plain data only: `defn`, `let`, `loop`, `fn`, `try`, macros, patterns, the [libraries of Clojure](#other-libraries-of-clojure) and [channels](#channels), but no types, no tests and no Blood code. For channels, write `(require '[clojure.core.async :refer [chan go >! <!]])` first. A `go` ends with its line, or with its function. A line can take 5 seconds, and calls can be 10,000 deep.

## What works now

- `ns`, `defn`, `deftest`, `is`, `println`. A type is written `n :- i64`. With no type, a value is [plain data](#plain-data-with-no-types).
- `let`, `if`, `do`, `loop`, `recur`, `when`, `cond`, `case`, `if-let`, `when-let`, `doseq`, `->`, `->>`, and [more macros](#functions-and-macros-of-clojure)
- `+ - * / quot rem mod inc dec`, `= not= < > <= >=`, `and or not`, `str`
- `:pre`, `:post`, `:needs`, `:fails`
- `try`, `catch`, `finally`, `throw`, `ex-info`, `ex-message`, `ex-data`
- [methods](#methods): `defmulti`, `defmethod`, `derive`, `isa?`, `prefer-method`
- [protocols and records](#protocols-and-records): `defprotocol`, `defrecord`, `extend-type`, `extend-protocol`, `reify`
- [traits](#traits-protocols-for-types): `deftrait`, and `extend-type` for your types and the traits of Blood
- [libraries](#other-libraries-of-clojure): `clojure.string`, `clojure.set`, `clojure.walk`, `clojure.pprint` and more
- `defservice`, `deflayer`, `provide`, `defer`, `errdefer`
- `pmap`, `pvalues`, `race`, `with-timeout`, `Thread/sleep`
- [channels](#channels): `chan`, `go`, `>!`, `<!`, `alts!`, `timeout`, `merge`, `pipeline`
- [transactions](#transactions): `ref`, `dosync`, `alter`, `ref-set`
- [a sandbox](#a-sandbox-for-code-that-you-do-not-trust) for code that comes as text, with `perform` and `handle` in it

## Parameters and patterns

```clojure
(defn area [{:keys [w h]}] (* w h))            ; (area {:w 2 :h 3})
(defn dist [[x1 y1] [x2 y2]] ..)               ; (dist [0 0] [3 4])
(defn total [start & more] ..)                 ; (total 1 2 3)
(defn draw [shape & {:keys [color]}] ..)       ; (draw "box" :color "red")
(defn main [& args] ..)                        ; bloonk run FILE -- a b

(let [{:keys [host port] :or {port 80} :as all} options] ..)
(let [{id :id [x y] :point} thing] ..)         ; each name with its key
(let [[first-one & more :as all] [1 2 3]] ..)
```

- The same patterns work in `let`, `fn`, `defmacro` and `doseq`. A part that is not there is `nil`.
- With types: `[{:keys [age]} :- User]`, and `[& xs :- (Vec i64)]`. The names in `[a b]` are plain data, or `[a :- i64 b]`.
- `more` is `nil` when there are no more arguments. With a type such as `(Vec i64)`, it is an empty vector.
- `(if-let [x v] a b)` and `(when-let [x v] ..)` take plain data, or an `Option`, and then `x` keeps its type.
- `(case x 1 "one" (2 3) "few" :key "k" "else")` compares with fixed values. With no last value, all else is a failure.
- `(doseq [x xs :when (> x 1) y ys :let [z (+ x y)]] ..)` walks through all of them. `:while (< x 9)` ends the walk through the list before it, and the lists around it go on.
- `:or` gives a value when the key is not there, and `:as` names the whole value. On a struct, `{a :a}` and `:as` work too. `:or` is only for plain data.
- `loop` takes only plain names.

**More than one list of parameters.** The number of values picks the list:

```clojure
(defn greet
  ([] (greet "you"))
  ([name] (greet "Hi" name))
  ([word name & others] (str word ", " name "!")))

(fn ([a] a) ([a b] (+ a b)))                   ; the same for a function value
(defmacro unless ([test] nil) ([test x] ..))   ; and for a macro
```

- Each list can have its own types and options: `([r :- i64] :- i64 {:pre [(> r 0)]} ..)`. A call with a wrong number of values is a mistake that `bloonk check` finds.
- In Blood, each list is a function of its own: `greet_0`, `greet_1`, and `greet_more` for the one with `&`. Blood code calls them by these names.
- `recur` goes to the start of its own list.

**`letfn`** is for local functions that call each other:

```clojure
(letfn [(even [n] (if (= n 0) true (odd (dec n))))
        (odd [n] (if (= n 0) false (even (dec n))))]
  (even 10))
```

## Methods

`defmulti` names a function that looks at the data, and its value picks the method:

```clojure
(defmulti area :shape)
(defmethod area :circle [{:keys [r]}] (* 3 r r))
(defmethod area :rect [{:keys [w h]}] (* w h))
(defmethod area :default [_] 0)                ; for all other values

(area {:shape :rect :w 2 :h 5})                ; 10

(defmulti join (fn [a b] [(string? a) (string? b)]))
(defmethod join [true true] [a b] (str a b))
```

- With no method for a value and no `:default`, the call is a failure: `` `area` has no method for `:line` ``.
- A method can be in another file: `(defmethod s/area :square [x] ..)`, see [Methods in other files](#methods-in-other-files). In a REPL, you can add and change methods at any time.
- When all methods have the same type for a parameter or for the result, the function has it too. A method says its own `:needs` and `:fails`.
- `(defmulti area :shape :default ::other)`: here `::other` is the value for all others, and `:default` is a value as each other one.
- There is no `remove-method`, `methods`, `get-method` or `prefers`, and a value cannot be a class such as `String`: use a [protocol](#protocols-and-records).
- In Blood, the method for `:circle` is the function `area_for_circle`, and the one for `:app.main/circle` is `area_for_app_main_circle`.

### Tags that are a kind of other tags

`derive` says that one tag is a kind of another one. A method for the parent then works for the child too:

```clojure
(derive ::circle ::shape)                      ; at the top level: a fact for the whole program
(derive ::square ::shape)
(derive ::square ::rect)

(defmulti describe :kind)
(defmethod describe ::shape [_] "a shape")     ; also for ::circle
(defmethod describe ::rect [_] "a rectangle")
(prefer-method describe ::rect ::shape)        ; a square is both

(defmulti hit (fn [a b] [(:kind a) (:kind b)]))
(defmethod hit [::shape ::shape] [_ _] "bump") ; each part of a vector by itself

(isa? ::circle ::shape)                        ; true, and also (isa? [::circle 1] [::shape 1])
(parents ::square)                             ; #{:app.main/shape :app.main/rect}
(ancestors ::square)                           ; the parents, and all above them
(descendants ::shape)                          ; #{:app.main/circle :app.main/square}
```

- `::circle` is the keyword `:app.main/circle`, with the namespace of its file. `::s/circle` has the one of `[app.shapes :as s]`.
- A tag is a keyword or a quoted symbol, and it has a namespace.
- **A fact counts in the whole program**, also in the files that do not need its file. `derive` stands at the top level, because Bloonk must know all facts before the program runs. `(underive ::square ::rect)` takes one away, for the files that load later too.
- The method for the nearest tag wins. When two methods fit and none is better, the call is a failure, and `prefer-method` says which one is better. What you say about a parent holds for its children. In some of these cases, the answer of Clojure depends on the hidden order of its table: it fails, or it takes one of the methods. Bloonk always takes the most special one.
- A value in `prefer-method` can be a call, such as `(prefer-method describe (main-tag) ::shape)`. Then the program works it out at each call of `describe`, so its code cannot call `describe`, and cannot use the outside world.
- In a REPL, each of these can be a line at any time.

**A hierarchy of your own** is a value. The functions take it first, and work in each place:

```clojure
(defn kinds []
  (-> (make-hierarchy)
      (derive :circle :shape)                  ; here, a tag needs no namespace
      (derive :ball :circle)))

(isa? (kinds) :ball :shape)                    ; true
(descendants (kinds) :shape)                   ; #{:circle :ball}
(underive (kinds) :ball :circle)               ; a new hierarchy

(defmulti draw :kind :hierarchy (atom (kinds)))
```

- `:hierarchy` takes `(atom H)`, as in Clojure. Bloonk works it out when it compiles, so `H` has only `make-hierarchy`, `derive`, `underive` and calls of functions with no parameters in the same file. Such a `defmulti` does not see the facts of the program.
- `derive` with two tags in a function is a mistake. Clojure changes the facts of the whole program there. Here, a function gives a new hierarchy back.

The full example is `examples/methods.bloonk`.

## Protocols and records

A record is a map with a type. A protocol names functions, and the type of the first value picks the code:

```clojure
(defprotocol Shape
  (area [this])
  (scale [this n]))

(defrecord Circle [r]
  Shape
  (area [_] (* 3 r r))                         ; the code sees the fields
  (scale [this n] (assoc this :r (* r n))))

(extend-protocol Shape                         ; for data that is there already
  nil (area [_] 0)
  String (area [s] (count s))
  Object (area [_] 1))                         ; for all but nil

(area (->Circle 2))                            ; 12
(map area ["four" nil :x])                     ; [4 0 1]
(map->Circle {:r 5})                           ; #app.main.Circle{:r 5}
(:r (->Circle 2))                              ; 2
```

- `(extend-type Circle Shape (area [c] ..))` adds methods to one type. A later one for the same type and protocol takes the place of the one before.
- The other types are `String`, `Long`, `Double`, `Number`, `Boolean`, `Object`, `nil`, and with `clojure.lang.` before them `Keyword`, `Symbol`, `Fn`, `IPersistentMap`, `IPersistentVector`, `IPersistentSet`, `ISeq`, `Sequential` and `IRecord`.
- `(instance? Circle x)`, `(satisfies? Shape x)` and `(record? x)` ask for the type. `(Circle. 2)` is the same as `(->Circle 2)`.
- All functions for maps work on a record. It is equal only to a record of the same type. Without one of its keys, such as after `(dissoc c :r)`, it is a plain map.
- A field can have a type: `(defrecord User [name :- str age :- i64])`. Then `->User` and `map->User` check it.
- With no method for a type, the call is a failure: `` `area` of `Shape` has no method for `:x` ``.
- The protocol, the record and the methods can be in different files: `(extend-type s/Circle n/Named ..)`, see [Methods in other files](#methods-in-other-files). In a REPL, you can add and change all of them at any time.
- When a type has methods for a protocol, but not this one, the call is a failure. The method of `Object` is not for it, as in Clojure.
- A method says its own `:needs` and `:fails`, as with `defmulti`. Its `:pre` and `:post` see only its parameters, and not the fields or the locals around a `reify`: check those in the body.
- A record is plain data, so it works in atoms, refs, tasks, channels and a [sandbox](#a-sandbox-for-code-that-you-do-not-trust). When Blood must check all fields before the program runs, use a [`defstruct`](#data-and-types).
- There is no `extend`, `definterface`, `:extend-via-metadata`, and no methods of `Object` such as `toString`. `deftype` makes a [type with a rule](#data-and-types).
- `recur` in a method of a `defrecord` or a `reify` gives all values but the first one: `(scale [_ n] (recur (dec n)))`.
- In Blood, the method of `Circle` is the function `area_for_Circle`.

### A value with methods

`reify` makes a value with methods, and its type needs no name. The code sees the locals around it:

```clojure
(defn ring [outer inner]
  (reify Shape
    (area [_] (- (* 3 outer outer) (* 3 inner inner)))
    (scale [_ n] (ring (* outer n) (* inner n)))))

(area (scale (ring 3 1) 2))                    ; 96
(map area [(ring 3 1) (->Circle 1) "four"])    ; [24 3 4]
```

- The value holds copies of the locals that its code uses. So they must be plain data: a struct needs `{:derive [Data]}`, and an atom, a ref, a channel or the failure from a `catch` cannot go in. Read it first: `(let [now @a] (reify ..))`.
- A method can print, read files and use services, with its own `:needs` and `:fails`. A function value cannot do that, so a `reify` is the way to give such code to another function.
- It can have more than one protocol. Each list of parameters stands alone: `(scale [_ n] ..) (scale [_ x y] ..)`.
- Nobody can look into the value: `(:outer r)` is `nil`, `(map? r)` is `false`, and `count` and `assoc` are failures. Only its text shows the locals: `#app.main.ring/reify-1{:outer 3, :inner 1}`. `edn/read-string` refuses this text, because a text from outside could put other locals behind your methods.
- Two of them are equal when they come from the same place in the code and hold equal values. In Clojure, each one is equal only to itself.
- It works in vectors, maps, sets, refs and atoms. When it holds a function, it cannot go into a ref, an atom, a task or a `def`.
- It cannot go into a [sandbox](#a-sandbox-for-code-that-you-do-not-trust) or out of it, but the code in a sandbox can have its own.
- When you have a function with the name `reify`, that one wins.
- In a REPL, `(def r (reify ..))` keeps the code of its line. A value from a function gets the new code when you change the function. If this code needs a local that the value does not have, the call is a failure: make the value again.

The full example is `examples/records.bloonk`.

## Traits: protocols for types

A protocol is for plain data, and picks the code when the program runs. A trait is for values with types: Blood picks the code before the program runs, and refuses a call for a type that has none.

```clojure
(deftrait Priced
  "What has a price."
  (price "In cents." [self] :- i64)            ; the doc comes before the parameters
  (with-tax [self n :- i64] :- i64             ; default code, for a type without its own
    (+ (price self) (quot (* (price self) n) 100)))
  (dearer [self other :- Self] :- Self         ; `Self` is the type itself
    (if (> (price other) (price self)) other self)))

(defstruct Item [name :- str, cents :- i64])

(extend-type Item
  Priced (price [item] (:cents item))          ; only the names: the trait has the types
  Show   (show [item out] (.push (mut out) (:name item))))    ; a trait of Blood, for `str` and `println`

(price (Item {:name "tea" :cents 300}))        ; 300
(with-tax (Item {:name "tea" :cents 300}) 10)  ; 330
```

| You have | Use |
|---|---|
| maps, records, values of many kinds in one vector, code from a [sandbox](#a-sandbox-for-code-that-you-do-not-trust) | `defprotocol` |
| methods that print, read files or need a service | `defprotocol`, `reify` or a [service](#services-and-layers) |
| `defstruct`, `defenum`, `i64`, `str` and other types, where a missing method must be a mistake before the start | `deftrait` |
| a type of yours that must work with `println`, `<` or the key of a map of Blood | `extend-type` with `Show`, `Ord`, `Eq` or `Hash`, or only `{:derive [..]}` |

**A function for each type with a trait** says so in `:types`:

```clojure
(defn total [xs :- (Vec T)] :- i64 {:types [(T Priced)]}
  (reduce + 0 (map price xs)))
```

- The type can be a `defstruct`, a `defenum` or a `deftype`, a type from Blood code, a number such as `i64` or `f64`, `str`, `bool`, or one with parts such as `(Vec Item)`. A struct with type parameters needs them, such as `(Pair i64)`, and there is no code for each `(Pair T)` at once. All plain data together is the type `Val`. The names of Clojure, such as `String`, are for protocols, and a record is plain data too. Bloonk tells you when you mix the two.
- One `extend-type` can have more than one trait. Each function without default code must be there. A later one for the same type and trait takes the place of the one before, as for protocols.
- The first value has no type in the trait, because it is of the type itself. It can be `(mut self)` or `(move self)`. A value with no type is plain data, and then the function can fail.
- A function of a trait cannot use the outside world, so there is no `:needs`. It can fail when the trait says so: `(price [self] :- i64 {:fails [bloonk.data.Bad]})`. This is the failure of `throw` with `ex-info`, and of wrong plain data.
- It has one list of parameters, with no `& more`.
- Default code knows only that the type has the trait. So it uses the functions of the trait, and cannot read a field.
- A `:pre` or `:post` cannot call a function of a trait, because Blood cannot show that the code of each type ends.
- A call needs a value whose type Bloonk knows. Plain data has none: write `(let [x :- Item m] (price x))`.
- **Traits of Blood** work in the same form: `std.Show`, `std.Ord`, or `r/Rated` with `[app.rates :as r]`. `Eq`, `Hash`, `Ord` and `Show` need no `std.`. All functions that have no code in Blood must be there: `Ord` has `cmp` and `unordered`. Call one with the name of its trait: `(std.Ord/cmp a b)`, `(r/Rated/stars x)`.
- **In other files**, the trait is `p/Priced`, and its functions are `(p/price x)`, or `price` from `:refer`. Each file can add types. But either the trait or the type must be of your package: for `i64` with `std.Show`, put the number into a `defstruct` of your own.
- `:derive` and `extend-type` cannot both give a type the same trait. A `:linear` type cannot have a trait from `deftrait`.
- In a REPL, you can change all of them. When a trait gets a new function with no default code, your types from before do not have it. Bloonk tells you which ones, and a call of it stops the program until you send the `extend-type` again.
- Traits work in compiled code, also in WebAssembly. They do not work on the web page, in a `sandbox`, or in the text of a Blood function.
- In Blood, this is a normal trait, `app.main.Priced`, with the function `app.main.price` for it. Blood code can write `impl app.main.Priced for Pen { .. }`. It must have all functions, and can call the default code: `app.main.with_tax_by_default(x, n)`. A generic function in Blood that calls `app.main.price(x)` needs `T: app.main.Priced + std.Clone`.

The full example is `examples/traits.bloonk`.

## More than one file

```clojure
(ns app.main
  (:require [app.tools :as t :refer [unless]]
            [std.text :refer [trim]]))
```

- `:as` gives a short name, and `:refer` gives the name itself. Both work for functions, types and macros, from Bloonk and from Blood.
- A command on one file also translates and checks all `.bloonk` files that it needs: the ones in its `:require`, and the ones that a Blood file there calls. Blood loads the whole package, so a file that any Blood file calls is a part of the work too, until it has its own Blood code. They can be in each folder of the package.
- `bloonk test` runs only the tests of the file that you name.

### Methods in other files

A file can add methods to a `defmulti` or a protocol of another file, when it has that file in its `:require`:

```clojure
(ns app.squares
  (:require [app.shapes :as s :refer [Named]]))

(defmethod s/area :square [{:keys [w]}] (* w w))
(extend-type s/Circle Named (label [_] "a circle"))
(defrecord Square [w] Named (label [_] (str "square " w)))
```

- **Only the files that a program needs count, as in Clojure.** The program is the file of your command, and all files that it needs. `bloonk test shapes.bloonk` does not know the methods in `squares.bloonk`, if `shapes.bloonk` does not need that file. So two programs in one package can have different methods for the same value.
- When two files have a method for the same value or type, the file that loads later wins, as in Clojure. A file loads after the ones in its `:require`. Two methods for one value in the same file are a mistake.
- A method with `:needs` or `:fails` gives them to the whole function. So each caller must say them too, also in the file with the `defmulti`.
- The facts of `derive` count in all files of the program. In two files, a fact that others say already is no mistake.
- A macro runs before the other files are there, so its own code sees only the methods and the facts of its file.
- A REPL belongs to one file. In the REPL of `shapes.bloonk`, the methods of `squares.bloonk` are not there, also when another REPL has them.
- In Blood, the method is a function of the file that has its code: `app.squares.app_shapes_area_for_square`.
- When code in Blood starts the program, it uses what the last command wrote. So run `bloonk check` last on the file that needs all others.

## Data and types

```clojure
(deftype Percent :- u64 (<= % 100))            ; Blood refuses (half 150)

(defenum Shape
  Empty
  (Circle [r :- i64])
  {:derive [Eq Show]})

(defstruct User [name :- str, age :- i64] {:derive [Eq std.Json]})

(defn area [s :- Shape] :- i64
  (match s                                     ; Blood refuses a missing case
    Shape/Empty 0
    (Shape/Circle r) (* 3 r r)))
```

- Make a value: `(User {:name "Ann" :age 41})`. Read it: `(:name user)`. Change a copy: `(assoc user :age 42)`.
- Take it apart: `(let [{:keys [name age]} user] ..)`.
- In a `match`, a variant with one value can be `(Shape/Circle r)`. One with more values needs their names: `(Shape/Box {:keys [w h]})`. Only a variant such as `Item(i64, str)` of a Blood file has places: `(Line/Item a b)`.
- `{:linear true}` is for a thing that must be closed exactly once. A function that closes it says `[(move t) :- Ticket]`.
- Type parameters: `{:types [T]}`, or `{:types [(T std.Ord)]}` with a rule for the type. Your own rules are [traits](#traits-protocols-for-types).
- Vectors and maps: `[1 2]`, `{"a" 1}`, `conj`, `assoc`, `get`, `count`, `map`, `filter`, `reduce`, `(fn [x] ..)`, `#(* 2 %)`.
- `conj` and `assoc` change the value in place at its last use, and a copy before that. So your values never change.

## Plain data, with no types

A parameter or a result with no type is a `Val`: its kind is known only when the program runs, as in Clojure.

```clojure
(defn older [user years]
  (assoc user :age (+ (:age user) years)))

(older {:name "Ann" :age 41} 1)                ; {:name "Ann", :age 42}
```

- Keywords, `nil`, `{:a 1}` and mixed vectors such as `[1 "a" :b]` are plain data. `[1 2]` and `{"a" 1}` have types, until they meet plain data.
- `(:a m default)` works too. There are about 170 [functions of Clojure](#functions-and-macros-of-clojure) for plain data. In a test, only `nil` and `false` are false. `or` and `and` give a value.
- Sets: `#{1 2}`, `(set xs)`, `(disj s 1)`, `(set? x)`, `conj`, `contains?`, and `(filter #{:a :b} xs)`. A set keeps the order in which its items came.
- `(pr-str x)` writes EDN. `clojure.edn/read-string` reads it. `(edn/read-string {:eof x} text)` gives `x` for a text with no value.
- `match` works too: `nil`, `:red`, `1`, `"a"`, `(or 1 2)`, `(Val/Int n)`, `(Val/Text s)`, `(Val/Vector xs)`, and `:else` at the end.

**Functions are plain data too.** You can store them, pass them and return them.

```clojure
(defn adder [n]
  (fn [x] (+ x n)))

(map (adder 10) [1 2 3])                       ; [11 12 13]
((comp str (partial * 2)) 4)                   ; "8"
(apply + 1 [2 3])                              ; 6
```

- `(fn [x] ..)`, `#(* 2 %)`, the name of a function, and names such as `+` or `inc` are values. So are keywords and maps: `({:a 1} :a)`.
- A `fn` with a name can call itself: `(fn down [n] (if (= n 0) :end (down (- n 1))))`.
- Parameters of `fn` can have types: `(fn [x :- i64] :- str ..)`. A call with wrong data is then a failure.
- A function value holds copies of the locals that it uses. A struct among them needs `{:derive [Data]}`.
- A function value cannot use the outside world yet. Call such a function by its name.

**A typed place stays strict.** A `Val` enters it only through a check, which Bloonk adds.

```clojure
(defstruct User [name :- str, age :- u64] {:derive [Data]})

(defn read-user [text :- str] :- User
  (clojure.edn/read-string text))
```

- `{:derive [Data]}` lets a struct become a map, and a map become a struct. It works for `defenum` and `deftype` too.
- Wrong data is a failure with a text: ``bloonk: `:age`: wanted a whole number, found `"old"` ``. `main` shows it, and a test fails with it.
- This failure is `bloonk.data.Bad`. It is the only one that Bloonk adds to `:fails` by itself.
- A variant with no fields is a keyword, such as `:Guest`. A variant with fields is `[:Admin {:level 2}]`.
- Contracts and models work only on typed values, because they cannot fail.
- Bloonk writes the code behind this to `bloonk_data.blood`, next to your `package.blood`.

## Functions and macros of Clojure

These work as in Clojure, on plain data and on typed values:

| For | Functions |
|---|---|
| each item | `map`, `mapv`, `map-indexed`, `mapcat`, `keep`, `keep-indexed`, `filter`, `filterv`, `remove`, `reduce`, `reduced`, `run!` |
| a part of a list | `first`, `second`, `last`, `rest`, `next`, `butlast`, `ffirst`, `nth`, `take`, `drop`, `take-last`, `drop-last`, `take-while`, `drop-while`, `take-nth`, `split-at`, `split-with`, `subvec`, `peek`, `pop` |
| a new list | `range`, `repeat`, `repeatedly`, `iterate`, `cycle`, `doall`, `dorun`, `list`, `list*`, `vector`, `vec`, `cons`, `conj`, `concat`, `into`, `interleave`, `interpose`, `flatten`, `replace` |
| order and groups | `sort`, `sort-by`, `reverse`, `distinct`, `dedupe`, `group-by`, `partition`, `partition-all`, `partition-by`, `frequencies`, `max-key`, `min-key` |
| maps and sets | `get`, `get-in`, `assoc`, `assoc-in`, `update`, `update-in`, `update-vals`, `update-keys`, `dissoc`, `merge`, `merge-with`, `select-keys`, `zipmap`, `reduce-kv`, `find`, `key`, `val`, `keys`, `vals`, `hash-map`, `hash-set`, `set`, `disj` |
| questions | `some`, `every?`, `not-any?`, `not-every?`, `contains?`, `empty?`, `seq`, `not-empty`, `empty`, `count`, `nil?`, `some?`, `true?`, `false?`, `number?`, `int?`, `integer?`, `float?`, `string?`, `keyword?`, `symbol?`, `map?`, `vector?`, `list?`, `set?`, `seq?`, `coll?`, `record?`, `sequential?`, `fn?`, `ifn?` |
| numbers | `max`, `min`, `abs`, `zero?`, `pos?`, `neg?`, `even?`, `odd?`, `==`, `compare`, `int`, `long`, `double`, `parse-long`, `parse-double`, `bit-and`, `bit-or`, `bit-xor`, `bit-not`, `bit-shift-left`, `bit-shift-right` |
| functions | `apply`, `partial`, `comp`, `complement`, `constantly`, `identity`, `juxt`, `fnil`, `every-pred`, `some-fn` |
| [transducers](#transducers) | `transduce`, `sequence`, `eduction`, `completing`, `cat`, `halt-when`, `reduced?`, `unreduced`, `ensure-reduced` |
| names and text | `str`, `pr-str`, `subs`, `format`, `name`, `namespace`, `keyword`, `symbol`, `boolean` |

The macros: `when`, `when-not`, `if-not`, `when-let`, `if-some`, `when-some`, `cond`, `condp`, `case`, `for`, `doseq`, `dotimes`, `->`, `->>`, `as->`, `some->`, `some->>`, `cond->`, `cond->>`, `doto`, `letfn`, `lazy-seq`, `lazy-cat`, `comment`.

```clojure
(for [x (range 4) :when (odd? x) y [:a :b]] [x y])     ; [[1 :a] [1 :b] [3 :a] [3 :b]]
(for [x [1 2 3] y (range 9) :while (< y x)] [x y])     ; [[1 0] [2 0] [2 1] [3 0] [3 1] [3 2]]
(reduce (fn [m w] (update m w (fnil inc 0))) {} words) ; how often each word is there
(some-> user :address :city str/upper-case)            ; nil when one part is not there
```

- On a vector or a list, each function works at once: `(take 2 (map f [1 2 3]))` calls `f` three times. On a [lazy sequence](#lazy-sequences), it makes only the items that somebody needs.
- A list function gives plain data. In a place with a type it is checked: `(let [xs :- (Vec i64) (range 5)] ..)`.
- `zero?`, `pos?`, `neg?`, `even?`, `odd?`, `max` and `min` on typed whole numbers keep the type. So `:pre [(pos? n)]` works.
- `update`, `update-in`, `into`, `assoc`, `assoc-in` and `conj` change a value in place at its last use, so a loop with them is fast. A single `conj` on a list is the exception: it moves all items. Use `into`, or a vector.
- `(update m k add x)` and `(reduce add {} xs)` with your own `add` are fast too when `add` is in the same file. So is `(assoc m k (conj (get m k) x))` when `k` is a name or a fixed value. A function of another file copies the old value each time, so write its first parameter as `(move old)`.
- Your own function or local with the same name wins: `(defn take [n] ..)`. The macros and the patterns still use the functions of Clojure. The names of the macros are not free for you.
- `+`, `-`, `*`, `max`, `min`, `and` and `or` take at most 2,000 values in one call. For more, put the values into a vector, and use `reduce`, `some` or `every?`.
- `(format "%5.2f %s" x name)` does what Java does, with `%s`, `%d`, `%f`, `%e`, `%x`, `%o`, `%b`, `%n`, `%%`, the flags `-`, `0`, `+`, `,` and a blank, and places such as `%2$s`. A number below 0 always shows 64 bits in `%x` and `%o`. In Clojure, one from `compare` or `int` shows 32. Bloonk does this too when the call stands in the `format`: `(format "%x" (compare 1 2))` is `ffffffff`. With a local between them, it is `ffffffffffffffff`.
- `doto` is for steps that do something with a value, such as `println`. Values never change, so `(doto {} (assoc :a 1))` gives `{}`.
- Text is not a list of characters: `(first "abc")` is a failure. `(get s 1)` is `nil` when `s` is plain data, and Bloonk refuses it when it knows that `s` is text. Use `subs`, or `clojure.string`.
- Not here yet: `rand`, `printf` and `prn`.

## Lazy sequences

A list whose items are made only when somebody needs them. So it can have no end:

```clojure
(take 5 (iterate inc 0))                       ; [0 1 2 3 4]
(first (filter (fn [x] (> x 1000)) (map (fn [x] (* x x)) (range))))   ; 1024
(map vector [:a :b] (range))                   ; [[:a 0] [:b 1]]
(take 3 (for [x (range) :when (odd? x)] x))    ; [1 3 5]
(for [x (range) :while (< x 3)] x)             ; (0 1 2)

(defn fibs [a b]
  (lazy-seq (cons a (fibs b (+ a b)))))
(take 8 (fibs 0 1))                            ; [0 1 1 2 3 5 8 13]
(let [[a b & more] (fibs 1 2)] ..)             ; `more` is lazy too
```

- These make one: `(range)`, `(iterate f x)`, `(cycle xs)`, `(repeat x)`, `(repeatedly f)`, `lazy-seq` and `lazy-cat`.
- These give a lazy sequence when they get one: `map`, `mapcat`, `for`, `map-indexed`, `filter`, `remove`, `keep`, `keep-indexed`, `take-while`, `drop`, `drop-while`, `rest`, `next`, `cons`, `conj`, `concat`, `interleave`, `interpose`, `partition`, `partition-all`, `partition-by`, `distinct`, `split-at` and `split-with`.
- These stop early: `first`, `second`, `nth`, `take`, `some`, `every?`, `empty?`, `zipmap`, and a `reduce` that gets a [`reduced`](#transducers). All others need each item, such as `count`, `sort`, `vec`, and a `doseq` with no `:while`.
- **`(count (range))` does not hang.** It is a failure: ``this sequence has no end: use `take` to get a part of it``. `println` shows the first 10 items: `(0 1 2 3 4 5 6 7 8 9 ...)`. For a sequence of your own, Bloonk cannot know this, so the failure comes after 10,000,000 items. A `filter` that finds nothing more in `(range)` runs for ever, as in Clojure.
- **A sequence does not keep its items.** Code that walks through it twice makes them twice. The result is the same, because a function value cannot use the outside world. When the work is slow, keep the part that you need: `(let [xs (vec (take 100 (primes)))] ..)`.
- The code in it is a function value, with the same [rules](#plain-data-with-no-types). A `map` whose function prints or needs a service works at once, so its list must have an end.
- **`for` can have a lazy list in each place**: `(take 3 (for [x [1 2] y (range)] [x y]))` gives `[[1 0] [1 1] [1 2]]`. One lazy list is enough for a lazy result, and then no list goes further than somebody needs. When all lists are whole, `for` works at once and gives a vector, and Clojure gives a lazy sequence.
- A `for` that prints or needs a service works at once too, and a `:while` ends it also on a list with no end: `(for [x (range) :while (< x 3)] (show x))`.
- In an atom, a ref, a channel, a task or a `def`, a lazy sequence becomes a list. One with no end is refused there.
- A comparison cannot fail in Blood. So when the code of a sequence fails inside of an `=`, the program stops. `println` and `str` show `#<failed: ..>` then.
- With lazy lists, `(reduce concat lists)` puts them inside of each other, and is slow from about 100 lists on. `(apply concat lists)` and `mapcat` are slow only from about 1,000 on.
- There is no `realized?`.

The full example is `examples/lazy.bloonk`.

## Transducers

Steps for the items of a list, without the list. You can use the same steps for each kind of result:

```clojure
(into [] (comp (map inc) (filter even?)) [1 2 3])         ; [2 4]
(transduce (map :n) + 0 [{:n 1} {:n 2}])                  ; 3
(into {} (map (fn [w] [w (count w)])) ["a" "bcd"])        ; {"a" 1, "bcd" 3}
(into [] (comp (map inc) (take 3)) (range))               ; [1 2 3]
(sequence (partition-all 2) [1 2 3])                      ; ([1 2] [3])
(into [] (halt-when neg?) [1 -2 3])                       ; -2

(defn long-words [n]                                      ; a transducer is a value
  (comp (remove nil?) (filter (fn [w] (> (count w) n)))))
(into #{} (long-words 2) ["a" nil "bcd"])                 ; #{"bcd"}
```

- A `partition-all` in the steps of another one, and so on, needs twice the time to compile for each level. Put the inner one in a function.
- These make a step when you leave out the list: `map`, `filter`, `remove`, `keep`, `mapcat`, `take`, `drop`, `take-while`, `drop-while`, `take-nth`, `map-indexed`, `keep-indexed`, `partition-all`, `partition-by`, `distinct`, `dedupe`, `interpose` and `replace`. `cat` and `halt-when` are steps too. `comp` puts them in order: the first one gets each item first.
- These use them: `(into to xf xs)`, `(transduce xf f start xs)`, `(sequence xf xs)`, `(eduction xf xs)`, and for channels [`(chan 10 xf)`](#a-channel-with-a-transducer) and [`pipeline`](#more-functions-for-channels). `sequence` and `eduction` are lazy when `xs` is.
- **Put the steps in the call when you can.** Then the compiler makes one loop from `into` and `transduce`, with no lists between the steps. The loop keeps the types, and its functions can print, read files and use services: `(into {} (map (fn [f] [f (std.sys.Fs/read_text f)])) files)`.
- A transducer that is a value, such as `(long-words 2)`, has the [rules](#plain-data-with-no-types) of all function values: it cannot use the outside world. It is slower too, because each step is a call.
- At the end, `transduce` calls `f` with one value. So `f` needs two lists of parameters: `(fn ([all] all) ([all x] ..))`. Or write `(completing (fn [all x] ..))`.
- **`(reduced x)` ends a `reduce` at once**, with the value `x`. So a `reduce` can work on a list with no end: `(reduce (fn [sum x] (if (> sum 20) (reduced sum) (+ sum x))) 0 (range))`. `reduced?`, `unreduced` and `ensure-reduced` are there too.
- **`(halt-when bad?)` ends all at the first item for which `bad?` is true, and that item is the value of the whole `into` or `transduce`**, with nothing around it. With a second function, `(halt-when bad? f)`, the value is `(f all item)`, where `all` is the result up to there: `(into [] (halt-when neg? conj) [1 -2 3])` gives `[1 -2]`. No other step sees this value, and `transduce` does not call its function with it.
- In `sequence`, `eduction`, a channel and `pipeline`, there is no place for such a value. So a `halt-when` only ends there: the items before it stay, and a channel closes. `f` gets `nil` for `all`, and its value goes away. (In Clojure, `f` gets the inside of the channel, and an `into` or a `reduce` over an `eduction` can still give the item or fail.)
- You can write a transducer of your own, as in Clojure. But a function value cannot change, so there is no `volatile!`: make a step that remembers something from the ones above.
- In `into` and `transduce`, your step can look at the result so far, such as `(count all)`. It cannot do this before a step that remembers something, such as `take`: `all` has what that step remembers too, so `(vector? all)` is false and `(count all)` fails. In `sequence`, `eduction` and a channel, there is no result so far.
- `(((take 2) conj) [] 1)` gives a value that only `transduce`, `into` and `sequence` can use, because the count is in it. In Clojure, the function has the count. The same is true for `(((halt-when neg?) conj) [] -1)`.
- Not here yet: `random-sample`.

The full example is `examples/transducers.bloonk`.

## Text

`(:require [clojure.string :as str])` works as in Clojure:

```clojure
(str/split "a, b,c" #",\s*")                   ; ["a" "b" "c"]
(str/join "-" (map str/upper-case ["a" "b"]))  ; "A-B"
(str/replace "a  b" #" +" " ")                 ; "a b"
```

- All of it is there but `escape` and `re-quote-replacement`: `blank?`, `capitalize`, `ends-with?`, `includes?`, `index-of`, `join`, `last-index-of`, `lower-case`, `replace`, `replace-first`, `reverse`, `split`, `split-lines`, `starts-with?`, `trim`, `trim-newline`, `triml`, `trimr`, `upper-case`.
- The results have types: `split` gives a `(Vec str)`, and `blank?` a `bool`.
- A pattern such as `#"[a-z]+"` can have characters, `.`, `\s`, `\d`, `\w`, `\S`, `\D`, `\W`, `[a-c]`, `[^a-c]`, `*`, `+`, `?`, `*?`, `+?`, `??`, `^`, `$` and `|`. Groups `( )` and `{2}` are refused when Bloonk reads the file.
- `split` and `replace` also take a plain string where Clojure wants a pattern. The new text of `replace` is always a string, and not a function.
- `(re-find ..)` and its family are not here yet.
- `upper-case` and `lower-case` change one letter into one letter, except `ß`. Java makes two letters from a few rare ones, such as `ŉ`.

## Other libraries of Clojure

```clojure
(ns app.main
  (:require [clojure.set :as set]
            [clojure.walk :as walk]
            [clojure.math :refer [sqrt PI]]
            [clojure.pprint :as pp]))

(set/union #{1 2} #{2 3})                      ; #{1 2 3}
(set/join orders items {:item :id})            ; each order with its item
(walk/keywordize-keys {"a" {"b" 1}})           ; {:a {:b 1}}
(* PI (sqrt 4))                                ; 6.283185307179586
(pp/print-table [{:name "tea" :cents 300}])
```

| Library | What it has |
|---|---|
| `clojure.set` | all: `union`, `intersection`, `difference`, `subset?`, `superset?`, `select`, `join`, `project`, `rename`, `rename-keys`, `index`, `map-invert` |
| `clojure.walk` | `walk`, `postwalk`, `prewalk`, `postwalk-replace`, `prewalk-replace`, `keywordize-keys`, `stringify-keys` |
| `clojure.data` | `diff` |
| `clojure.math` | `PI`, `E`, `sqrt`, `cbrt`, `pow`, `hypot`, `exp`, `expm1`, `log`, `log10`, `log1p`, `floor`, `ceil`, `round`, `rint`, `signum`, `floor-div`, `floor-mod`, `to-degrees`, `to-radians`, `sin`, `cos`, `tan`, `asin`, `acos`, `atan`, `atan2`, `sinh`, `cosh`, `tanh` |
| `clojure.pprint` | `pprint`, `print-table` |
| `clojure.edn` | `read-string` |
| `clojure.test` | `deftest`, `is`, `testing`, `are` |

[`clojure.string`](#text) and [`clojure.core.async`](#channels) have their own parts in this guide. `(doc set/join)` in the REPL says what a function does, with an example.

- `:as`, `:refer [a b]` and `:refer :all` work, and `(:require clojure.set)` with the full names in the code. `:refer :all` is only for the libraries of this table and `clojure.string`, and `(:use ..)` is refused. `math/PI` and `math/E` are numbers, so `(math/PI)` is refused.
- The functions are values: `(reduce set/union sets)`, `(map walk/keywordize-keys rows)`. `pprint` and `print-table` print, so they are not: call them.
- They work on plain data. A typed value goes in, and the result is checked in a place with a type: `(let [s :- (Set i64) (set/union a b)] ..)`.
- `(apply set/union sets)` is much faster than `(reduce set/union sets)` when there are many sets, because each step of the `reduce` copies the sum.
- A set keeps the order of its items, and Clojure has another one. You see it in `pprint` and `print-table` of a set, and in a `set/join` with no names: it takes the keys of the first map of each side.
- Records and values of a `reify` work in all of them. `walk/postwalk` gives a record of the same type, `pprint` shows a record as a map, and no library looks into a value of a `reify`.
- A function for `walk` cannot print, as each function value. In a map, it gets each entry as `[k v]`.
- `pprint` prints the same lines as Clojure, but `(pprint (map inc [1 2]))` shows `[2 3]`, because `map` gives a vector here.
- The last digit of `sin`, `exp`, `log`, `pow` and similar functions can be another one than in Java. `math/floor-div` and `math/floor-mod` refuse a number with a point, and `(math/floor-div x -1)` fails for the smallest number.
- A function for `walk` is copied for each part, with all values that it uses. For many replacements, `walk/postwalk-replace` with a map is faster.
- `(testing "text" ..)` runs its body, and also what stands in place of the text. A failed test shows the line of its `is`, and not the text. For `(are [x y] (= (inc x) y) 1 2, 5 6)`, it shows the line of the `are` and both values.
- Write `[clojure.test :refer [deftest is testing are]]`: `:as` is refused there. A test file can then run on Clojure too.
- Not here yet: `clojure.zip`, `clojure.data.json`, `cl-format`, `use-fixtures`. There is no Java, so there is no `clojure.java.io`: use `std.sys.Fs`.

The full example is `examples/libraries.bloonk`.

## Macros

A macro gets code as plain data, and gives new code. It runs while Bloonk compiles the file.

```clojure
(defmacro unless [test & body]
  `(if ~test nil (do ~@body)))

(unless (= 1 2) "a" "b")                       ; "b"
```

- `` ` `` starts a template. `~x` puts in one form, and `~@xs` puts in all items of `xs`. `'x` is code as it stands.
- A name that a macro makes ends with `#`: `` `(let [x# ~a] ..) ``. A plain `x` there could hide a name of the user, so Bloonk refuses it, also in a pattern, a method and a `match`: write `{x# :x}`, and not `{:keys [x]}`. For a field of a `defrecord` with methods, write `~'x`.
- With types, `if` takes only `true` and `false`. For a macro that must take each value, write `` `(let [x# :- Val ~a] (if x# ..)) ``.
- For work with code: `list`, `first`, `second`, `rest`, `next`, `cons`, `concat`, `empty?`, `vec`, `symbol`, `name`, `seq?`, `vector?`, `map?`, `symbol?`, `keyword?`, `string?`. They work in all your code.
- To refuse wrong code: `(throw (ex-info "what is wrong" {}))`. The user of the macro sees this text at their own line.
- A macro can make functions, types and tests. To make more than one, give a `(do ..)`.
- A macro can use the functions of its file. It cannot run another macro of its file, but the code that it makes can use all of them.
- A macro cannot use the outside world, and must end in 10 seconds.
- A macro works in other files too: `(t/unless ..)`, or `(unless ..)` after `:refer`. Its templates keep the names of their own file. After `:refer`, a local can have the name of the macro, but a call of this local is refused.
- Bloonk builds the macros of a file as a small program in `~/.cache/bloonk/`, and builds it again only after a change. Each program needs about 6 MB, and goes away some time after the folder of its file. You can also delete this folder when no Bloonk runs.

## Failures

```clojure
(defn check-age [age]
  (if (< age 0) (throw (ex-info "negative" {:age age})) age))

(try
  (check-age -1)
  (catch Exception e (str (ex-message e) (ex-data e)))
  (finally (println "done")))
```

- This works as in Clojure. Work with plain data that does not fit, such as `(+ x "a")`, is a failure of the same kind.
- A `throw` can stand in each place of a value, such as `(str "id " (or id (throw (ex-info "no id" {}))))`. The values before it run first. Three places are not ready: a `loop` with a `recur` that ends only with a `throw`, the function of a `map` or `mapv` that only throws, and a `throw` right after a number or a text in `and` or `or`.
- `Exception` is each failure. `ExceptionInfo` is only `ex-info` and wrong data.
- In a test: `(is (thrown? Exception (check-age -1)))`.

**Failures can have types.** Then a function says how it can fail, and Blood checks that somebody catches it.

```clojure
(defstruct Full [seats :- i64])

(defn book [n :- i64] :- i64
  {:fails [Full]}
  (if (> n 9) (throw (Full {:seats 9})) n))

(defn try-book [n :- i64] :- str
  (try
    (str "seat " (book n))
    (catch Full {:keys [seats]} (str "only " seats " seats"))))
```

- A `defstruct` or a `defenum` can be a failure. So can each failure of Blood: `(catch std.sys.IoError {:keys [path]} ..)`.
- Write `{:keys [..]}` for the fields, a name for the whole failure, or `_`. One variant of an enum is `(catch Load/Late e ..)`.
- A `catch` for a failure that cannot happen is refused.
- `(ex-message e)` of a type of your own needs `{:derive [Show]}`. Without it, the text is only the name of the type.
- After `(catch Exception e ..)`, `(throw e)` gives an `ex-info` with the same text, and not the old type.
- A stop of the program is not a failure: a typed number that is too big, a typed number divided by zero, or a broken `:pre`. Nothing can catch it. But in the `try` itself, a `quot`, `rem` or `mod` of two `i64` gives a failure for zero.
- `recur` cannot jump out of a `try`.
- A place with a type checks plain data inside the `try`: with `(let [n :- i64 (try (f) (catch Exception _ 0))] ..)`, `n` is 0 when `f` gives a text.

## Services and layers

A service says what a program asks from outside. A layer is one answer to it.
The same code then works with files in the program, and with memory in a test.

```clojure
(defservice Notes
  (save [name text])
  (find [name]))

(deflayer Memory :- Notes
  {:let [notes (atom {})]}
  (save [name text] (swap! notes assoc name text))
  (find [name] (get @notes name)))

(defn greet [name]
  {:needs [Notes]}
  (if (Notes/find name) "again" "first time"))

(deftest a-new-name
  (provide [Memory]
    (is (= (greet "Ann") "first time"))))
```

- The types and `:fails` are in the service: `(find [id :- i64] :- User {:fails [std.sys.IoError]})`. A layer has only the names.
- A layer can have parameters: `(deflayer Folder [path :- str] :- Notes ..)`, and then `(provide [(Folder "notes")] ..)`.
- A layer that uses other services says `{:needs [..]}`. `provide` takes more than one layer, and their order is not important.
- `:let` has the values that live as long as the `provide`. `:defer [(close file)]` has the calls for its end. A call also runs when a later value of the `:let` fails, and the call for the last value runs first.
- `(atom x)` is for a value that changes. It works only in the `:let` of a layer, with `@a`, `swap!` and `reset!`. It holds all plain data but functions. A change of a big value [copies only a small part](#transactions) of it. A task that reads `@a` does not wait for a `swap!`.
- `main` gets the services of Blood by itself, such as files and the clock. For your own service, write `provide`, or `{:default SomeLayer}` at the end of the `defservice`.
- A test gets nothing by itself. Blood has layers for tests: `std.sys.MemFs`, `std.sys.Clock.Fixed`, `std.sys.Env.Test`, `std.sys.Stdio.Null` and `std.sys.Stdio.Capture`.
- A layer that needs its own service wraps the layer before it. With `..` at its end, it passes on all functions that it does not have: `(deflayer Noon :- std.sys.Clock {:needs [std.sys.Clock]} (now [] 12) ..)`.

The full example is `examples/services.bloonk`.

## Tasks

Work that runs at the same time:

```clojure
(defn sizes [paths :- (Vec str)] :- (Vec i64)
  {:needs [std.sys.Fs std.tasks.Tasks] :fails [std.sys.IoError std.Malformed]}
  (pmap (fn [p] (count (std.sys.Fs/read_text p))) paths))

(let [[a b] (pvalues (f 1) (g 2))] ..)         ; both at the same time, then both results
(race (ask server-1) (ask server-2))           ; the first answer wins, and the other work stops
(try (with-timeout 100 (ask server-1))         ; 100 milliseconds
  (catch std.tasks.Timeout _ :too-late))
```

- `pmap` works as `map`: the results have the order of the list. If calls fail, the failure of the first one in the list comes back.
- In `pvalues`, `race` and `with-timeout`, a failure stops the other tasks.
- No task outlives its form, so nothing runs on in secret.
- A function that starts tasks says `{:needs [std.tasks.Tasks]}`. `main` and tests get the threads by themselves.
- Plain data goes into a task and comes out as a copy. So two tasks never change the same value. For a shared value, use a [ref](#transactions), or an atom in a layer.
- A function that is a value cannot go into a task: `(pmap (fn [x] ..) xs)` is fine, but `(let [f (adder 1)] (pmap f xs))` fails. Write `(pmap (adder 1) xs)`. Each task makes its own function. So with `(pmap (adder (load)) xs)`, `load` can run again for each value: give it a name first, `(let [n (load)] (pmap (adder n) xs))`.
- A layer that tasks use can have typed parameters and atoms, but no parameters of plain data.
- Only `Thread/sleep` and waiting for files or the network can stop early. A pure calculation runs to its end. No `(catch Exception ..)` takes the failure that stops a task at `Thread/sleep` or at a channel, also when it is the layer of a service that waits, but `finally` runs. Only in a layer for a service of another file, whose function cannot fail with plain data, it does: so give a loop there an end of its own.
- `(Thread/sleep 100)` works everywhere, not only in tasks.

## Channels

Tasks that send values to each other, as in `clojure.core.async`:

```clojure
(ns app.main
  (:require [clojure.core.async :refer [chan go go-loop >! <! close! timeout alts!]]))

(defn squares [xs]
  {:needs [std.tasks.Tasks]}
  (let [in (chan 10) out (chan)]                ; room for 10 values, and for none
    (go (doseq [x xs] (>! in x))                ; a task
        (close! in))
    (go-loop []
      (let [x (<! in)]                          ; nil when `in` is closed and empty
        (if (nil? x) (close! out) (do (>! out (* x x)) (recur)))))
    [(<! out) (<! out)]))

(let [[x from] (alts! [c (timeout 100)])]       ; the first one that has a value
  (if (= from c) x :too-late))

(<! (go (f 1)))                                 ; a `go` gives a channel with its result
```

- There are `chan`, `go`, `go-loop`, `thread`, `>!`, `<!`, `close!`, `timeout` and `alts!` with `:priority` and `:default`, and [more functions](#more-functions-for-channels). `>!!`, `<!!`, `alts!!` and `thread` do the same as `>!`, `<!`, `alts!` and `go`: all of them work in a `go` and outside of it.
- **A `go` ends with its function, or with the `provide` around it.** At its end, the function waits for each task that does something for others: it prints, uses files or another service, or has a channel or a [ref](#transactions) that comes from outside. The same is true for a task that puts values into a [channel whose steps](#a-channel-with-a-transducer) do this. All other tasks are stopped, because nobody can get their values. So a slow task does not hold up `(alts! [c (timeout 100)])`, and a `go` that makes numbers for ever is fine.
- A function with a `go` says `{:needs [std.tasks.Tasks]}`. `main` and tests get the threads by themselves.
- A channel goes into a function as `[c :- Chan]`. It cannot go into a map or a vector of plain data, and it cannot leave the function that made it. So make the channel first, and pass it on:

```clojure
(defn numbers [c :- Chan, n]                    ; not: a function that makes `c` and gives it back
  (dotimes [i n] (>! c i))
  (close! c))

(let [c (chan)]
  (go (numbers c 5))
  (<! c))
```

- **No program hangs in silence.** When all tasks wait for each other, each step of your code that waits fails: `all tasks wait for each other, so the one at line 12 waits for ever`. The hidden tasks of `mult`, `pub`, `pipe` and the [functions next to them](#more-functions-for-channels) do not fail with it: when your code catches the failure, they still give on later values. This does not see a wait inside a `pmap`, a `pvalues` or a `race`, and it waits for a task that can still go on, such as one with a timer.
- When a `go` fails, the step that takes its result gets the failure, or a step that waits for the task. If there is none, the function fails at its end. In Clojure, the failure is only printed.
- A `go` that prints a tick for ever holds its function for ever. Give it a channel that ends it: `(alts! [stop (timeout 1000)])`.
- A task stops only where it waits: at a channel, a timer or `Thread/sleep`. A pure calculation runs to its end. A `catch` in the task does not hold it, and `finally` runs.
- The values go in as copies, and a function cannot be one of them. `nil` cannot either.
- Each task that waits needs a thread, and so does each call of a function with a `go`. On most computers there are about 240 threads, and a new `go` waits for a free one. When none can come free, it fails: `` there are too many `go` that wait ``. Bloonk cannot see all tasks that hold a thread, so this can need 10 minutes or more.
- Not here yet: `take!`, `mix`, `split`, `pipeline-async` and `promise-chan`.
- In [WebAssembly](#webassembly), all tasks share one thread.
- The rules for waiting are [proved in a model](verify/channels.bloonk), and so are the ones for [`mult` and `pub`](verify/mult.bloonk) and for [a channel with a transducer](verify/chan-flow.bloonk).

### A channel with a transducer

Each value goes through the steps on its way into the channel, as in `core.async`:

```clojure
(let [c (chan 10 (comp (filter odd?) (map inc)))]
  (go (doseq [x [1 2 3]] (>! c x)) (close! c))
  [(<! c) (<! c) (<! c)])                       ; [2 4 nil]

(chan 10 (partition-all 100))                   ; packs of 100. `close!` sends the last, smaller one
(chan 10 (distinct))                            ; each value only once
(chan 1 (take 3))                               ; closes itself after 3 values
(chan 9 (halt-when bad?))                       ; closes itself at the first bad value, which goes away
(chan (a/sliding-buffer 1) (map read-price))    ; only the newest one, after the step
```

- The channel needs room for 1 value or more. The room counts what comes out of the steps. They can make more values than there is room for, and then the next `>!` waits.
- `>!` and `close!` go on when the steps are done, so what they print stands in the same order as in Clojure.
- **A failure of a step goes to the `>!` with the bad value**, and in Clojure it is only printed. After that, the channel is broken: who takes from it gets the values from before the failure, and then the failure. Each later `>!` fails too. If one bad value must not stop the others, catch it in the step: `(keep (fn [s] (try (read-order s) (catch Exception _ nil))))`. So `chan` takes no function for failures as a third value.
- Write the steps in the call, and they can use files and services. Or call a function of yours that gives a transducer: `(chan 10 (good-orders 5))`. A local, as in `(let [xf (map inc)] (chan 10 xf))`, is refused, because a function value cannot go into a task.
- The steps run in a task of their own. So the function says `{:needs [std.tasks.Tasks]}`, and the channel needs a thread like a `go`.

### More functions for channels

```clojure
(require '[clojure.core.async :as a :refer [chan >! <!]])

(chan (a/sliding-buffer 10))                    ; full: the oldest value goes away. `>!` never waits
(chan (a/dropping-buffer 10))                   ; full: the new value goes away
(a/offer! c 1)                                  ; puts only when it need not wait: `true`, or `nil`
(a/poll! c)                                     ; takes only when it need not wait: a value, or `nil`
(a/put! c 1)                                    ; puts, and does not wait: `true`, or `false` for a closed channel

(a/to-chan! [1 2 3])                            ; a channel with these values
(a/onto-chan! c [1 2 3])                        ; puts them all, and closes `c`
(<! (a/into [] c))                              ; all values of `c`, when it closes
(a/pipe from to)                                ; from one channel to another
(a/merge [c d])                                 ; one channel with the values of both

(a/pipeline 4 out (comp (map f) (filter ok?)) in)   ; 4 tasks work on the values. The order stays

(let [m (a/mult c)]                             ; each value of `c` goes to all taps
  (a/tap m x)
  (a/tap m y)
  (a/untap m x))
(let [p (a/pub c :kind)]                        ; `(:kind value)` is the topic of a value
  (a/sub p :order x)                            ; `x` gets the values with the topic `:order`
  (a/unsub p :order x))
```

- `pipeline` takes a [transducer](#transducers). As in Clojure, each value goes through it alone, so `(take 2)` or `(distinct)` starts again for each one. `pipeline-blocking` does the same as `pipeline`.
- A `mult` takes the next value when all taps have the last one, so a slow reader stops the others. In a `pub`, it stops only its own topic. A buffer helps: `(a/tap m (chan 10))`. As in `core.async`, a value on its way to a tap still waits after `close!`. So first `untap` the channel and read what is left, and then close it.
- With no tap for a value, it goes away. At the end of `c`, all taps close. `(a/tap m x false)` keeps `x` open.
- A `mult` and a `pub` have the type `Chan`, so they go into a function as `[m :- Chan]`. The second value of `pub` is code that runs in its task, such as `:kind` or `(fn [x] ..)`.
- When a call makes the function of a `pipeline` or a `pub`, as in `(map (adder (load)))`, each of its tasks makes it once.
- `merge` needs its channels in `[ ]`.
- `pipe`, `onto-chan!` and `pipeline` close their last channel at the end. With `false` as the last argument, they do not.
- All of them start tasks, so they end with their function too, and it says `{:needs [std.tasks.Tasks]}`. `offer!`, `poll!` and `put!` start none.
- The value of a `put!` keeps its place in the channel, also when the function that put it ends. `put!` takes no function that runs after it.

The full example is `examples/channels.bloonk`.

## Transactions

Values that change together, as in Clojure:

```clojure
(defn transfer [accounts :- Ref log :- Ref from to n]
  (dosync
    (alter accounts update from - n)
    (alter accounts update to + n)
    (alter log conj [from to n])
    (when (neg? (get @accounts from))
      (throw (ex-info "not enough money" {:who from})))))   ; puts back both refs

(let [accounts (ref {:ann 100 :bob 50}) log (ref [])]
  (transfer accounts log :ann :bob 30)
  @accounts)                                                ; {:ann 70 :bob 80}
```

- There are `ref`, `dosync`, `alter`, `ref-set`, `@r` and `ensure`. `commute` does the same as `alter`.
- **All or nothing.** After a failure, each ref has its old value again. A `dosync` in another one is a part of it.
- **A body runs once.** Clojure can run it again, so there it must not print. In Bloonk it can.
- One transaction runs at a time, and the others wait. A task that only reads does not wait: it gets the values from before the transaction. So keep a `dosync` short. It cannot start tasks, sleep or use channels: Bloonk refuses this, or the `dosync` fails. But in a layer, Bloonk sees no sleep, and sees a task or a channel only when the function there has a ref. A `dosync` that waits for one can wait for ever.
- To read two refs that must fit together, read them in one `dosync`: `(dosync (+ @a @b))`. A transaction can end between two reads outside of it.
- A ref ends with the function that made it. So make it first, and pass it on as `[r :- Ref]`. It cannot go into a map or into a function value. In `pmap` and `go` it works. A layer with a `Ref` parameter cannot have a function that takes another ref. When its caller has other refs and cannot see this one, a `dosync` in the layer is a transaction of its own: a failure of the `dosync` around the call does not undo it.
- Each ref of a function makes its transactions a little slower. So in a long loop, call a function that makes the ref.
- Like an atom, a ref holds all plain data but functions.

**Refs share their parts.** The old and the new value of a ref have most of their parts in common, so a change of a big map copies only a small part of it.

- This works for the functions of Clojure that change data, such as `assoc`, `update`, `conj`, `into` and `update-in`.
- It works for your own functions too: `(alter r (fn [m] ..))`, and `(alter r pay :ann 5)`. Bloonk makes a second version of them for this. A step that needs all of the value, such as `sort`, `vals` or `map`, still gets a copy.
- `pay` can be in another file, if that file has no `main` and the value of the ref is the first value of `pay`.
- A function from `partial` or `comp` gets a copy of the whole value.
- `(get @r k)`, `(:k @r)`, `(get-in @r [k l])`, `(contains? @r k)` and `(count @r)` copy nothing else. `@r` alone is a copy of the whole value.
- An atom shares its parts in the same way, with `swap!` in the place of `alter`.
- A loop inside of one function for `alter` or `swap!` keeps each of its steps in memory until the function ends, about 2 KB for one `assoc`. Many `alter` in one `dosync` do not.
- A map in a ref or an atom with more than 8 entries does not keep the order of its keys.

The rules are [proved in a model](verify/refs.bloonk). The full example is `examples/refs.bloonk`.

## A sandbox for code that you do not trust

`sandbox` runs code that comes as text while your program runs, for example from an AI agent or from a user. The code can calculate, but it cannot touch anything outside. It can only ask, and your program answers:

```clojure
(defn run-agent [code :- str]
  {:needs [Files]}
  (sandbox code {:steps 1000000}
    (:read [path] (Files/load (check-path path)))
    (:write [path text] (Files/save (check-path path) text))))

(run-agent "(perform :write \"src/a.txt\" (str (perform :read \"src/a.txt\") \"!\"))")
```

- `(perform :read "a")` is an effect: a question with a name and values. The clause with this name is the answer. It is code of your program, so it can use services, files and locals, and a value can have a type: `(:read [path :- str] ..)`. A lazy sequence in an answer becomes a list, and one with no end, such as `(range)`, is a failure. This is also true when the answer is a function such as `(partial nth (range))` and the code calls it. Write `(fn [i] (nth (range) i))` in place of it: this is work of your program, and the steps do not count it, so check `i` first.
- An answer can be a function for the code, such as `(partial reduce +)` or `repeatedly`. A function of Clojure runs as a part of the code, so its steps count, and it can call the functions of the code. A `fn` or `defn` of yours is work of your program: nobody counts its steps, and it cannot call a function of the code.
- `sandbox` gives the value of the last form of the code.
- **An effect with no clause is refused before the first step.** So the clauses are the full list of what the code can do.
- A failure in a clause goes to the code, at the place of its `perform`. So `(throw (ex-info "no" {}))` is how you say no, and the code can catch it.
- A failure of the code, a mistake in its text and the end of its steps are failures of the `sandbox`. Catch them with `(catch Exception e ..)`. When the code gives `ex-info` data with a lazy sequence of more than 1,000 items in it, the data becomes a text.
- `println` in the code is the effect `:println` with one text. Without a clause for it, the code cannot print. The code cannot use this name for something else.
- For a dry run, change the layer and not the code: with `(provide [DryRun] (run-agent code))`, all writes go to an atom, and no file changes. `examples/agent.bloonk` shows it.
- The rules are in your program, and the code cannot see or change them. When the code gives new code, run that in a `sandbox` too: the one around it pays for its steps. A function that comes from another sandbox does not run: this is a failure that the code can catch.

**Limits.** The code has at most `:steps` steps. Without this option it has 10,000,000, which is less than a second. Each part of a value that a step makes or copies counts as a step. A step that only looks costs the same for each size: `get`, `nth`, `count`, `first`, `(:name user)` and `(seen x)` copy only what they give. A `conj` or `assoc` in a `recur`, as in `(recur (inc i) (conj out x))`, copies nothing when it is the last value that changes, so put it there. All data of the code at the same time can have 500,000 parts, which is about 300 MB of numbers, and less than 1 GB when it is many small maps. The code cannot catch the end of its steps or of its memory. The text can have 100,000 characters and 2,000 definitions, and each method, each protocol of a record and each part of a `reify` is one of them. Many facts of `derive` next to many methods are refused: 400 facts can have about 90 functions from `defmulti`. So are many `prefer-method` next to many methods. Code that needs too much work before its first step is refused too, for example with very many names or with macros in macros. In a `deftest`, use a small number of steps, because Blood runs tests more slowly.

**The steps count each sandbox in your clauses, but no other work of them.** When a clause runs new code in a `sandbox`, its steps come from what the sandbox around it has left, and it never gets more than that, also with a larger `:steps` of its own. Bloonk reads and checks the new text before its first step, and that costs too: about 1,000 steps for a short text, 10 for each letter of a long one, and more for many macros. All ways to a sandbox count: a function, a function value, a method, a service with its layer, and tasks that the clause starts. When nothing is left, the code around ends with `the code needs more steps than it can have`, and it cannot catch this. When only the `:steps` of the inner one are gone, that is a failure of its `perform`, and the code can catch it.

```clojure
(defn run-agent [code :- str]
  (sandbox code {:steps 5000000}                         ; for this code and for all code that it runs
    (:run [new] (sandbox (str new) {:steps 1000000}))))  ; at most 1,000,000 of them each time
```

- Tasks that run at the same time in one clause use the same steps. Each of them pays after some 100,000 steps and at its end, so together they can use a little more before they stop.
- When the clause sends code through a channel to a task that started outside of it, the clause does not pay for that. The same is true for a task that your own Blood code starts with `fork`.
- When the code uses a function of Clojure from an answer, such as `repeatedly`, Bloonk makes its code ready in the middle of the steps. This costs no steps yet.
- Other work of a clause costs no steps. So check what the code asks for, and count how many times it asked when a clause is slow, for example in the atom of a layer.

**The code is plain data only,** as on the [website](https://esshka.github.io/bloonk/#repl): `defn`, `defmulti`, records, protocols and `reify`, `let`, `loop`, `fn`, `try`, the macros of Clojure, patterns, and the [libraries of Clojure](#other-libraries-of-clojure) but `clojure.core.async` and the tests of `clojure.test`. `pprint` there is the effect `:println`. It has no types, no `def`, no `defmacro`, no channels and no Blood code.

**What a sandbox does not do:**

- It checks what the code asks, and not what your answer does with it. Check each path and each name in the clause. When the clause starts a shell or another program, that program needs a sandbox of the system.
- A path can become a link to another file after your check. Open the file in a way that does not follow links, or keep the folder away from others.
- It is a part of your program, and not a process of its own. When you need a second wall, run the program itself in a container.

### Effects inside of the code

In a sandbox and on the website, the code can answer effects itself:

```clojure
(handle (let [x (perform :choose [1 2 3])
              y (perform :choose [10 20])]
          (+ x y))
  (:choose [xs k] (mapcat k xs))               ; k is the rest of the program
  (:return [x] [x]))                           ; => [11 21 12 22 13 23]
```

- The last parameter of a clause is `k`: a function that goes on where the `perform` was, with its value. Call it one time, many times or never. It is a value, so you can also keep it for later.
- `(:return [x] ..)` changes the value of the body. It is optional.
- An effect goes to the nearest `handle` that has its name, and then to the clauses of the `sandbox`. A `perform` in a clause goes further out.
- When nobody calls `k`, a `finally` around the `perform` does not run. When `k` runs two times, the `finally` does too.

`perform` and `handle` do not work in the compiled part of a program, and `sandbox` does not work in a package that has `bloonk` in its `deps`. The full example is `examples/agent.bloonk`.

## Clean up with defer

```clojure
(let [file (std.sys.Fs/open path std.sys.OpenHow/Append)]
  (defer (std.sys.Fs/close_quiet file))
  (std.sys.Fs/write_all file "one more line\n"))
```

- `(defer ..)` runs at the end of the body that it is in, also after a failure. The last `defer` runs first.
- `(errdefer ..)` runs only after a failure. A failure of its own is dropped, because the first one counts. The same is true for a `defer` after a failure. A `finally` is different: there the last failure counts, as in Clojure.
- A stop of the program, such as a number that is too big, runs neither of them.
- Blood refuses a loop over a new list with a type inside a `defer`, such as `(defer (println (map f (conj xs 1))))` with `[xs :- (Vec i64)]`. Put the loop in a function, and call it.

## Proofs

First add Blood's `verify` package to your own package: `blood pkg add verify`.

**A property** must be true for random values. Bloonk tries 200, and shows the values if one is wrong.

```clojure
(defproperty reverse-twice [xs :- (Vec i64) :in [0 9]] {:trials 500}
  (= (rev (rev xs)) xs))
```

**A model** has states and steps, and `verify` visits every state that the steps can reach.

```clojure
(defmodel airlock [interlock]                      ; a switch for each safety rule
  (start (State {:inner Door/Shut :outer Door/Shut}))
  (actions Action/Inner Action/Outer)
  (step [s :- State, a :- Action] ..)              ; an (Option State), None if the step is not allowed
  (never "both doors are open" [s] ..)
  {:deadlock true})                                ; it must never stop
```

- `bloonk test` says `Proved for all 3 states`, or shows each step to the bad state.
- Bloonk also checks a **broken twin** for each switch: the model with this switch set to `false`. A twin must break a rule, and each `never` must be broken by a twin. If not, your model does not test what you think, and Bloonk refuses it.
- A model that cannot leave its start fails, because it tests nothing.
- The state cannot have floats or plain data: `0.0` and `-0.0` are equal, and so are `(1 2)` and `[1 2]`, but code can see the difference. Use whole numbers and a `defstruct`.
- A `never` and a property have one test. Write `(or a b)` or `(and a b)` for more.
- `Proved` is about the **model**, not about other code. Use the same functions in the model and in your program.
- A property is not a proof. Bloonk says so in its output.
- A model with more than 100,000 states is not proved. Make it smaller, or set `{:max-states 1000000}`.
- If a property stops the program (for example a number that is too big), Blood cannot show the values.

The full example is `examples/airlock.bloonk`.

## Use Blood code

Bloonk reads the signature of each Blood function that you call, and makes the call fit.

- Full path: `(std.text.trim s)`. Short name: `(:require [std.text :as t])` in `ns`, then `(t/trim s)`.
- Method: `(.trim s)`. Field: `(:name user)`. Bloonk must know the type of the value.
- `move`, `.clone()` and `?` come by themselves. A value moves at its last use, and is copied before that.
- Only a change is visible: `(.push (mut xs) 1)`. It works on a local from `let`, or on a parameter written as `(mut xs)`.
- `main` gets its `:needs` and `:fails` from its calls. Other functions must say them. If you forget, the error shows the exact text to add.
- `.bloonk` and `.blood` files in one package can call each other. A Blood function gets `& more` as one last list.
- `main` can be in a Blood file too: `bloonk check FILE.bloonk` makes the Blood file for your code, and then `blood run my.app.main` starts the program.

## Bloonk inside a Blood file

You can write Bloonk code in a `.blood` file, in the text of a function. This needs no `bloonk` command: Blood runs the compiler of Bloonk during its own build.

Add the package once:

```sh
blood pkg add github:esshka/bloonk@lib-v0.37.0 --caps Stdio
blood pkg lock
```

`--caps Stdio` lets your code in these functions print. The package has no other rights. If a function has another service of Blood in its `needs`, such as `std.sys.Fs`, add its right to `caps` in `package.blood`: `caps: [.Stdio, .Fs]`.

```rust
namespace shop

/// The names of all adults, in order.
/// (->> users
///      (filter (fn [u] (>= (:age u) 18)))
///      (map :name)
///      (sort))
@derive(bloonk.Code)
pub fn adults(users: Vec<User>) -> Vec<str> fails { bloonk.data.Bad } { adults_code(users)? }

/// (if (< n 2) n (+ (fib (- n 1)) (fib (- n 2))))
@derive(bloonk.Code)
pub fn fib(n: u64) -> u64 { fib_code(n) }
```

- From the code on `adults`, Blood makes the function `adults_code` with the same parameters and result. Call it in the body. Blood checks it like all other code, and `blood show --expanded shop.adults_code` shows it.
- The code starts at the first line with a `(`. The lines before it are normal text.
- The types come from the Blood function: numbers, `str`, `bool`, `Vec`, `Map`, `Option`, a slice such as `[i64]`, your structs and enums, and `bloonk.data.Val` for plain data. A struct that becomes plain data needs `@derive(bloonk.data.Data)`.
- Work on plain data can fail. Then `adults_code` fails with `bloonk.data.Bad`, so write `?` after it, and `fails` in the row of the function.
- All functions and macros of Clojure from this guide work, and the libraries of Clojure have the short names `str`, `set`, `walk`, `data`, `edn`, `math` and `pp`. A `first_name` of Blood is `first-name` or `first_name` in the code. `(defn half [x] ..)` before the last form is a function for this code only, and it cannot have `:pre` or `:post`.

**Calls of Blood code.** The code can call its own function, and each service in the `needs` of the function: `(Prices/with-tax cents)`. To call your own functions, list them once in a trait of your own, and use it in place of `bloonk.Code`:

```rust
@deriver(bloonk.derive_code, uses: [shop.half, shop.price_of, shop.Unknown], outputs: ["fn {T}_code", "fn {T}_parts"])
pub trait Code {}

/// (let [cents :- i64 (? (price-of name))] (half cents))
@derive(Code)
pub fn half_price(name: str) -> i64 fails { Unknown } { half_price_code(name)? }
```

Here only Blood knows the types of these functions, so you help with three things:

- The result of such a call is plain data, or it has the type that you write with `:-`. A call that can fail needs `(? ..)`.
- A parameter of the type `bloonk.data.Val` needs plain data: `(let [v :- Val n] (f v))`. A parameter goes into the call as a copy, and so does a local that you use again: this takes time for a long `Vec`.
- In `uses`, write the failure types of a function or a service after it, as `shop.Unknown` above. `(catch Unknown {:keys [name]} ..)` needs this, and so does `(ex-message e)` for a function with two or more kinds of failure. For `(ex-message e)`, each of these types must have `Show`.

**What works only in a `.bloonk` file:** tasks, channels, atoms, refs, layers, tests, `defmulti`, the facts of `derive`, `::a`, records, protocols and `reify`, traits, your own types and your own macros. A [hierarchy of your own](#tags-that-are-a-kind-of-other-tags) works. A function with type parameters or a `mut` parameter cannot have such code.

**Limits of Blood's build:** the code of one function can have about 60 simple lines, or about 30 lines that are full of calls. After that, Blood says `step_budget_exceeded`. There can be about 15 brackets inside of each other. Some macros make brackets that you do not see: a `cond` or a `condp` with more than 10 tests, a `some->` with more than 4 steps, a `for` with a `:when` after each list, and many `when` inside of each other can be too much. Then give a part a name with `let`, or make two functions.

A package can have both kinds of files. Then the `bloonk` command uses the code of the package `bloonk` too, so plain data is the same type in both. Channels and `Thread/sleep` do not work in `.bloonk` files of such a package.

The full example is [`test/inside/shop.blood`](test/inside/shop.blood).

## Different from Clojure

- With types, `/` is only for floats, and `mod` of whole numbers only for `i64`. Blood refuses the other use. `mod` and `quot` of a number with a point give plain data.
- There are no ratios. `(/ 7 4)` on plain data is a failure, and `(/ 8 4)` is `2`.
- With types, `and`, `or` and tests in `if` take only `true` and `false`.
- Very big and very small floats print as `1e21`, not `1.0E21`.
- A typed whole number that is too big stops the program, and so does its division by zero outside of a `try`. In plain data both are failures.
- With types, `+ - * / < >` and `reduce` do not mix whole numbers and numbers with a point: Blood refuses `(* 2 1.5)` and `(reduce + 0 [1.5])`. A literal, `count` and a local with a number have a type, also when you write none. Write `(* 2.0 1.5)`, or `(double n)` for a whole number `n`.
- When the function for `sort` gives a number with a point, `-0.3` is below zero. Clojure takes only the whole part of it.
- A `fn` cannot have `:pre` or `:post`. In a `case`, a list inside of the `( )` cannot be a value.
- `map` and `filter` on a vector or a list work at once, and give a vector. So `conj` puts a new item at the end. They are lazy only on a [lazy sequence](#lazy-sequences), which does not keep its items.
- `(dissoc record :key)` always gives a plain map. In Clojure, that is so only for the fields of the `defrecord`.
- `` ` `` gives a namespace only to the names that its file defines. Another `` ` `` inside it needs a `~` between the two.
- Two function values, or two values of a `reify`, are equal when they come from the same place in the code and hold equal values.
- `derive` and `underive` with two tags work only at the top level of a file, and only with keywords and symbols. See [Tags](#tags-that-are-a-kind-of-other-tags).
- `(get xs 0)` gives an `Option`. `(get xs 0 default)` gives the value.
- `assoc` on a vector with a type fails with `std.NotFound` if the place is after the end. As in Clojure, the first place after the last item is right.
- `(list? (rest xs))` is true, also for a vector `xs`: a part of a collection is a list here, and a sequence in Clojure.
- EDN has no characters, tags or big numbers here.
- `a-b` and `a_b` cannot be used together: they have the same name in Blood. As data, a field of your `defstruct` has the key that you wrote, so `user_id` is `:user_id`. A field `user_id` of a struct in a `.blood` file is `:user-id`.
- `keys` and `vals` of plain data are `nil` for an empty map, as in Clojure. For a map with types, or in a place for a `Vec`, they are an empty vector.
- `(abs -9223372036854775808)` is a failure. Clojure gives the same number back, which is below zero.

## Limits

- An empty `[]` or `{}`, or `Option/None`, is plain data when nothing around it tells its type. Write `(let [xs :- (Vec i64) []] ..)` for a typed one.
- A changed copy of a big collection is a full copy, but not in a [ref](#transactions). Clojure always shares the old parts.
- `rest` and `next` copy the items that stay, so a `loop` with `(recur (rest xs) ..)` is slow for more than some thousand items. Use `reduce`, `doseq`, or a number for the place with `nth`.
- Plain data can be 2,000 levels deep in an atom, a ref, a channel, `compare` and `sort`, and 500 in the text for the EDN reader. Deeper data is a failure there. `=` and a key of a map have no such limit: there, 3,000 levels can stop the program. In `clojure.walk` and `clojure.data/diff`, this can happen with more than 500 levels.
- The text for wrong data does not say which line of your code asked for it.
- A function of a service cannot have `& more`, contracts or type parameters.
- A stop at run time in `bloonk run` shows the line of the `.blood` file.
