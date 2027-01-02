# Changelog

This file records all notable changes to Bloonk.
The format follows [Keep a Changelog](https://keepachangelog.com/en/1.1.0/).
The version numbers follow [Semantic Versioning](https://semver.org/spec/v2.0.0.html).
Before 1.0.0, a new minor version can break your code. The entry then says what to do.

## [Unreleased]

## [0.38.0] - 2027-01-02

### Added

- Try versions of a function on live data, in the REPL, with `bloonk eval` and in editors. `(draft price [item] ..)` keeps a version and changes no file, and `(compare-drafts (report items))` shows what the code of the file and each draft say. After a failure, `(compare-drafts)` takes the data of the failure. A draft never reads or writes anything: it gets the answers that your program got. `(keep-draft price 2)` writes the best one into the file, `(drafts)` shows all, and `(drop-drafts price)` forgets them. The [guide](GUIDE.md#try-versions-of-a-function-on-live-data) has the rest.
- `bloonk dev --page main.bloonk` also shows a [page](GUIDE.md#a-page-to-watch) for people who watch, and prints its address. It has the files with their functions, the `def` values, the failure that waits, the tests, and the last 200 questions of `bloonk eval` and of editors, with the one that runs now. Nobody can run code from it. Only this computer can open it, and only with the key in the address.
- Write traits, which are protocols for values with types: `(deftrait Priced (price [self] :- i64))` and `(extend-type Item Priced (price [x] (:cents x)))`. Blood picks the code before the program runs. A trait can have default code, and a type can be a `defstruct`, a `defenum`, a type of Blood, a number or a text. `{:types [(T Priced)]}` makes a function for each type with the trait. The [guide](GUIDE.md#traits-protocols-for-types) says when to use a trait and when a protocol.
- Give your types the traits of Blood: `(extend-type Item Show (show [x out] ..))` for `str` and `println`, `Ord` for `<`, `Hash`, `Eq`, and the traits of your Blood files.

### Changed

- The name `deftrait` is a form now. If your code has a function or a local with this name, rename it.
- `extend-type` with a `defstruct` or `i64` and a protocol says what to write. When Blood misses a trait, its hint shows the `extend-type`.
- When a clause of a `sandbox` runs another `sandbox`, the steps of the inner one come from what the outer one has left, and the inner one never gets more than that. To read and check the inner text costs steps too: about 1,000 for a short one, 10 for each letter of a long one, and more for many macros. When nothing is left, the outer code ends with `the code needs more steps than it can have`, which it cannot catch. This counts on each way: functions, function values, methods, `reify`, services, layers and tasks. Before, each inner sandbox had its own `:steps`, and nobody counted them together. If your program does this, give the outer one enough `:steps` for all code inside of it. A program with no `sandbox` in a clause works as before.
- `sandbox` uses `std.sync.latch_process_seed` of Blood to count its steps. If your program calls this function itself before its first `sandbox`, each `sandbox` is a failure that says so: remove the call.
- In a `sandbox`, a function of Clojure in an answer, such as `repeatedly` or `(partial reduce +)`, runs as a part of the code. Its steps count now, and it can call the functions of the code. Give the code more `:steps` when it needs them. A function that `juxt`, `complement` or `(map f)` of your program made refuses a function such as `(partial range)` from the code: `this function cannot run here`.

### Faster

- On the web page, in a `sandbox` and in the story after a failure, a loop does not copy a collection to read it with `get`, `nth`, `count`, `first`, a keyword and the like, or to add to it in a `recur` with `conj` or `assoc`. Such loops need time for their items and not for the items times the size.
- So `sort` and `sort-by` with a comparison of your own are fast there too: `(sort-by :a < xs)` for 2,500 maps on the page needed 9 seconds, and now about half a second. In a `sandbox`, they need much fewer steps.

### Fixed

- `prefer-method` with a call or a macro as a value works, such as `(prefer-method area (main-tag) ::shape)`, also in another file than the `defmulti`. Before, it did nothing in most cases. A value whose code calls `area` or uses the outside world is refused.
- `+`, `-`, `*`, `max`, `min`, `and` and `or` can have 2,000 values. Before, more than about 65 gave a message of Blood about deep code, and 600 crashed the compiler. More than 2,000 have a message of Bloonk.
- A `throw` can stand in each place of a value: in a vector, a map or a set, in `str`, `+` or `not`, and as the value of a local. Before, Blood refused it with a message about types. The values before it run first, as in Clojure. The [guide](GUIDE.md#failures) has three places that still do not work.
- `(format "%x" (compare 1 2))` is `ffffffff`, as in Clojure, where `compare` and `int` give a number with 32 bits. This counts for a call that stands in the `format`.
- `bloonk check other.bloonk` and the other commands work when a Blood file in the package calls `main.bloonk`, and no command made the Blood code of `main.bloonk` yet.
- In a terminal, `Ctrl-C` right after the start of a line always stops this line. Before, the REPL sometimes lost it, and a line with no end went on until the next `Ctrl-C`.
- In a REPL, a failure of data that does not fit a type, such as `"a"` for an `i64`, shows the call with its values, and the program waits there.
- In a `sandbox`, `((perform :f) (perform :g))` with `(partial repeatedly 1)` and `(partial reduce + 0 (iterate inc 1))` ends with `this sequence has no end`. Before, it ran for ever, and `:steps` did not stop it. The same is true for the other functions of Clojure that call a function.
- A `(partial reduce +)`, `(partial sort)` or `(partial map)` of your program works in a `sandbox` whose code does not use `reduce`, `sort` or `map` itself. Before, it said `wanted a function, found nil`.
- A `sandbox` counts a big answer of your program before it copies it.

## [0.37.0] - 2027-01-02

### Changed

- In a `sandbox`, a function of your program such as `(partial nth (range))` is a failure when the code calls it: `this sequence has no end`. Before, `(partial reduce + 0 (range))` ran for ever, and `:steps` did not stop it. A shorter lazy sequence becomes a list. Write `(fn [i] (nth (range) i))` when your clause must do this work.
- A `doseq` with more than 240 parts in its `[ ]` is refused at once in a `sandbox`, as a `for` is.
- A `:pre` or `:post` of a `fn` is also refused in the steps of `into`, `chan` and `pipeline`, in `transduce`, and in `pub`. Before, it did nothing there.
- In `bloonk repl` in a terminal, `Ctrl-C` at the prompt removes the code that is not complete, and gives a new prompt. Before, the next line was added to it.

### Faster

- `sort-by` with no comparison of your own, `map-indexed` and `keep-indexed` need much less time on the web page and much fewer steps in a `sandbox`: `sort-by` for 5,000 maps on the page needed more than 10 seconds, and now less than one.
- `group-by` needs about a third less time.

### Fixed

- After a caught failure of an `alter`, a long `dosync` does not keep all old values in memory any more.
- On the web page, `(bloonk-fn 0)` is an error at once. Before, such a line never ended.
- A Blood enum or struct with no commas at the ends of its lines works in `match` and `catch`.
- An `or` or `and` with more than 200 values of plain data gives a message. Before, a very long one crashed the compiler.
- `(rem 7.5 2)` is 1.5. Before, `rem` took no whole number next to one with a point.
- `(match t (Trouble/Named a b) ..)` for a variant whose values have names says what to write: `{:keys [first-name age]}`.
- A call of a function that can fail works with a `throw` as one of its values, such as `(Notes/save a (throw (ex-info "x" {})))`.
- The message for `{:keys [r]}` in a `match` of a template says what to write: `{:r r#}` or `~'r`.
- A `defmethod` in another file than its `defmulti` can have a macro or a name such as `clojure.core/inc` in its value.
- A Blood function can need a service of the `.bloonk` file that calls it. A file `app` can use a service of `app.tools`.
- `bloonk repl` starts when a Blood file in the package calls a `.bloonk` file that needs another one. Before, it refused names of files that it does not need.
- `(callers f)` does not show the name `f` in a quote, in a fixed value of `case`, or in the parameters of a `defprotocol` and the fields of a `defenum`.
- On a disk that ignores capital letters, as on macOS, `bloonk run Main.bloonk` for the file `main.bloonk` tells you the right name. Before, it told you to delete the file. When you change only the capital letters in the name of a file, the commands still work.
- A running server takes a new `ns` name of your file, also when the file has methods or types for other files. A refused `(ns ..)` line does not break the lines after it.
- `bloonk dev` stops its tests and ends at once when you stop it. Before, it waited until the tests were over.
- When the REPL behind a server ends, the next answer says that what you sent to it before is gone. Before, nobody said it after a time limit.

## [0.36.0] - 2027-01-02

### Security

- A short text in a `sandbox` cannot stop, block or fill the program around it any more. Each of these could do it: a `loop` with one name two times, `(bloonk.data/pull)`, `(Thread/sleep)` with no value, `(format "%é" 1)`, a `perform` with too few values, a very long pattern, `loop` in `loop`, `finally` in `finally`, macros that make much code, transducers with some hundred steps, and a `range` whose step is too small for its numbers.
- A `sandbox` counts all work: long patterns, functions that hold big data, `into` and `conj` on lists, and each `perform` below many `handle`. Code with more than 2,000 definitions, with more than about 240 steps of transducers inside of each other, or with too much work before its first step, is refused.
- Code in a `sandbox` cannot use names that start with `bloonk`, and `println` there is only the first word of a call. Before, a local with this name turned the memory limit off.
- A `defmulti` with many `derive` pays for its work in a `sandbox`, and one value with 200 levels does not turn the memory limit off.
- A lazy sequence that your program gives into a `sandbox` becomes a list there, and one with no end is a failure. Before, it could go past the limit for steps.
- A function from one `sandbox` does not run in another one. Before, it ran other code there.
- Keys that somebody chose to have equal hashes do not make plain maps and sets slow. This is also true for EDN from outside, for atoms and for refs. Typed maps of Blood, such as `(Map str i64)`, do not have this protection.
- The values of a REPL are in a folder that only you can read, and they are gone when the REPL ends. Before, other users of the computer could read them.
- `bloonk eval` uses only the server of the package of its file, and a message to the server has a size limit.
- A `\r` in the text of a function cannot put code into your program, also in a `defservice`.
- `edn/read-string` refuses the text of a `reify` value, such as `#app.main.ring/reify-1{:outer 3}`. Before, a text from outside could put its own locals behind the methods of your program.
- Code in a `sandbox` cannot make a failure that goes past `catch`, and in WebAssembly its symbols, such as `chan-0`, do not count as channels of your program. Before, such a failure could end the whole program, and such a symbol could keep it alive for ever.
- The commands refuse a package in which `.blood`, `.blood/bloonk` or a lock file in it is a link. Before, they made files and folders in the place behind the link. They also refuse a source file that is a pipe or a link to a device such as `/dev/zero`, which filled the memory.

### Changed

- `keys` and `vals` of an empty map and of `nil` are `nil`, as in Clojure. Before, they were `[]`. In a place for a `Vec`, and for a map with types, they are still an empty vector.
- As data, a field of a `defstruct` or of a variant of a `defenum` has the key that you wrote: `user_id` is `:user_id`. Before, it was `:user-id`. Change the key in EDN that you saved with an older version. With the old key, a field with a type `(Option ..)` is empty, with no message, and each other one is a failure.
- When a `finally` fails after a failure, its own failure counts, as in Clojure. Before, a compiled program gave the first one.
- A map or a set with the same key two times, such as `{:a 1 :a 2}` or `#{[1] [1]}`, is refused, in code and in EDN.
- Refused, because these did nothing before: `:pre` and `:post` in a `fn`, `:post` of a `main` that works with plain data, more than one test in a `defproperty` or a `never`, and a model that cannot leave its start.
- A model whose state has floats or plain data is refused. Use whole numbers, or a `defstruct` of them.
- An `offer!` in a function that a `dosync` calls is refused, as other channel calls in a `dosync` were before. Do it before or after the `dosync`.
- After a caught `waits for ever` failure, a `mult`, a `pub` or a `pipe` goes on and takes the later values of its channel, as in Clojure. Give other readers a channel of their own.
- The `:pre` of a `main` that works with plain data is checked. Before, it did nothing.
- A failure inside of an `is` is a failure of the test, as in Clojure, also with a `try` and a `catch` around the `is`. Before, the `catch` took it, and the test could pass.
- A call of a local that has the name of a macro from `:refer` is refused. Before, the macro ran in place of the local. Give the local another name, or use `:as` for the macro.
- Two files with the same `ns` are refused. Before, one of them won with no message. Give one of them another `ns`, or move it out of the package.
- `bloonk build` does not write over a file that is not a program, and the commands do not write over a Blood file that Bloonk did not make.
- `bloonk run` becomes your program, so each signal goes to it. Before, a stop signal for the command left the program alive.
- A second `bloonk nrepl` or `bloonk dev` in one folder ends with a message. `bloonk dev` writes `.nrepl-port` next to the `package.blood`.
- `bloonk test` says it when a test fails, and then passes in a second run. Before, such a test next to a property was hidden.
- A plain `x` in a template is refused in all patterns and loops of a macro, such as `for` and `{:keys [x]}`, in `match`, `catch`, `letfn` and `as->`, in the methods of `reify`, `defmethod`, `defrecord` and others, and as the name of a `fn`. Write `x#`, for example `(catch Exception e# ..)`. For a field of a `defrecord` with methods, write `~'x`.
- `sort` and `compare` put keywords with a namespace in the order of Clojure.
- A layer with a `Ref` parameter cannot have a function that takes another ref. Before, a `dosync` over both of them did not happen all together.
- A function with a `catch` around a call of a service can fail with `bloonk.data.Bad`. Blood code that calls it must handle this.
- In a Blood file, `(ex-message e)` for a failure type of your own gives the text of its value, such as `Unknown { name: Ann }`, so the type needs `@derive(Show)`. Before, the text was `a call that can fail`.
- In Blood code, `Val.Map` and `Val.Set` hold a `bloonk.data.Dict`, and not a `Map` or a `Set`. Make one with `bloonk.data.Dict.new()`. For a set, write `s.keys()` for `s.items()`, and `s.insert(x, ())` for `s.insert(x)`. For `get`, `is_empty` and `remove`, use `get_cloned`, `len() == 0` and `shift_remove`.
- Code in a `sandbox` pays for more of its work, so code near its `:steps` limit can need a higher one. A list as a value in the `( )` of a `case` is refused there, and `doseq` gives `nil`, as in Clojure.

### Added

- Use keyword arguments: `(defn draw [shape & {:keys [color]}] ..)`, and `(draw "box" :color "red")` or `(draw "box" {:color "red"})`. Before, all of these names were `nil`, with no message.
- Use `:>>` in `condp`: `(condp some [1 2 3] #{9} :a #{3} :>> inc)`.
- Use `(doall n xs)` and `(dorun n xs)`.
- Use `recur` at the end of `and` and `or`.
- Walk a map with types, such as `{"a" 1}`, with `map`, `filter`, `reduce`, `for` and `doseq`, and add to it with `conj`.
- Write `(assoc {} :a 1)` and `(assoc nil :a 1)` in compiled code.
- In a Blood file: a parameter such as `[i64]`, a helper with a text, helpers that call each other, and failure types in `uses`, so that `(catch Unknown {:keys [name]} ..)` works. The [guide](GUIDE.md#bloonk-inside-a-blood-file) has the rules.
- `quot`, `rem` and `mod` of typed numbers by zero give a failure that the `try` around them can catch. Outside of a `try`, they still stop the program.

### Faster

- `map` over two lists of 100,000 items needs less than a second. Before, it needed minutes.
- `distinct`, `some`, `take-while`, `partition` and others are fast on a long lazy sequence, and so are `update`, `update-in` and `assoc-in` in a loop that grows a collection.
- A loop with `(timeout n)` or `(go ..)` gives its memory back, and does not get slower.
- Code with many levels of arithmetic, of `->>` or of `transduce` compiles fast. Before, each level doubled the time.

### Fixed

- A `go` that changes a ref from outside runs to its end. Before, the change could get lost.
- What the steps of a channel print or save is not lost when the function ends, also behind a `mult`.
- `put!` and then `close!` keeps the value, and `alts!` takes each ready channel at some time.
- A `catch` around a wait does not take the stop of its task. Before, the function could wait for ever, also with `with-timeout`.
- When no thread comes free for a `go` because all of them wait, the `go` fails with a message after 10 minutes or more. Before, the program waited for ever.
- A failure of a `go` is not lost when somebody catches the failure of another one.
- A very big number of milliseconds does not stop the program.
- `reduce` ends also when the `reduced` value comes from another function or from a map.
- `mapv` and `filterv` always give a vector, and `distinct` keeps only one `nil` and one `false` of a lazy sequence.
- Your own `conj`, `get` or `reduce` does not change what the macros and the patterns of Clojure do.
- `alter` and `swap!` read the old value after their arguments run, and run the expression for the ref one time.
- `max` and `min` with a value that is no number, `mod` and `quot` with floats, also with types, `-0.0`, `(str (/ 1.0 0.0))`, and `parse-double` of `inf` give the same as Clojure.
- `(+ nil)` and `(* nil)` are `nil`, also with `apply` and `transduce`, and the maps of `data/diff` have their keys in the order of Clojure.
- `find`, `get` on a set and `select-keys` give the key that is in the collection.
- Data that is nested very deep does not stop the program when it prints.
- `merge-with` keeps the type of a record, `some-fn` can give `false`, `run!` stops at a `reduced`, and `update-in` works with an empty path.
- After `prefer-method`, the method for exactly this value wins. Before, the method for its parent could run. And a method whose value is a call, a `def` or a quoted keyword has its place in the hierarchy.
- `map`, `filter`, `reduce`, `for` and `doseq` work on a typed set, such as a `(Set i64)`.
- `recur` works in a function with a parameter `_`, `(Circle. 2)` makes a record of another file, `set/join` takes `nil` as its third value, a function can have the name `self`, and a local can have the name of a namespace.
- `bloonk dev` and the REPL go on when you change a protocol that an earlier line uses, and a saved method takes the place of one that you sent. A `defmethod` that you sent for a `defmulti` of the file stays after `:reload` and after a save.
- `(go-on)`, `(at ..)` and the story of a failure use the names of the right file, and work for a line with a `reify`.
- Completion in a large project is fast, and the help of an editor shows the function that you sent.
- The story after a failure, `(go-on)` and `bloonk dev` use the new code after each change, also when another file changes while the server compiles, when a Blood file is gone, and when a method or a macro of another file changes.
- One `def` with a value that has no text does not lose the other values of a REPL. This is also true for the website.
- A REPL whose server or folder is gone ends. Before, it started again for ever.
- One editor that does not read its answers, or a connection that fails, does not stop `bloonk nrepl` for the others.
- `(callers f)` finds each call next to a local with the same name, also in an `:or`, and the lines of Blood files that call the function. It does not list the local, or a field of a `defstruct`.
- `(source f)` shows all of a function that ends with a long text.
- When the program of a REPL dies between two lines, the next line still gets its own answer. Before, each later answer of `bloonk dev` was the one of the question before.
- A `.bloonk` file that is not UTF-8 stops only the command that needs it, and the message has its name.
- After a change of the fields of a type, each question for an old value of it fails. Before, a plain question showed the old value.
- `bloonk dev` in a folder with no `package.blood` ends, and its message names your file. And when the code of an earlier line does not fit any more, the message says what to do.
- On the website and in a `sandbox`, a function can have its full name, such as `clojure.core/map`.
- A `.bloonk` file that only a Blood file calls is translated again after a change.
- A `.bloonk` file that got another name leaves no old code. Before, `bloonk check` accepted a function that no file had any more.
- A REPL goes on when the Blood file of another file is gone, and `:reload` works after a `require` and a method for that file.
- On the website, a Tab before the program is there does not stop the lines after it.
- Macros work in a package with the name `macros` or `calls`.
- The programs of macros in `~/.cache/bloonk` go away after the folder of their file. You can delete the ones of older versions yourself.
- `(atom [1 2])` outside of a layer gets the message that only a layer can have an atom. Before, the compiler stopped.
- The errors for a `cond` with more than about 500 clauses, and for a workspace with the package `bloonk` and no `Dep` for it, say what to do.
- In WebAssembly, a `recur` runs the `defer` of its step, a program can call itself as deep as a native one, and values from a wait with a type are checked.
- In a Blood file, `first-name` in a quote stays as it is, `case` can have a text with a `$`, and two kinds of failure in one `try` work.

## [0.35.0] - 2027-01-01

### Added

- Use more libraries of Clojure: all of `clojure.set`, `clojure.walk` with `postwalk` and `keywordize-keys`, `clojure.data/diff`, `clojure.math`, and `pprint` and `print-table` of `clojure.pprint`. They work in programs, in the REPL, on the website, in a `sandbox` and in Blood files. The [guide](GUIDE.md#other-libraries-of-clojure) has the names and the rules.
- Use `testing` and `are` in tests: `[clojure.test :refer [deftest is testing are]]`.
- Write `[clojure.set :refer :all]`, and `(:require clojure.set)` with no brackets.
- Use `namespace` and `list?`.
- Give `clojure.edn/read-string` a value for an empty text: `(edn/read-string {:eof x} text)`. It works on the website too.
- Give a typed set, such as a `(Set i64)`, to functions for plain data.
- Your editor completes names, and shows what a function takes and does. It knows your files, Clojure, Bloonk and the code of Blood, and it can jump to a function. It answers also while your code runs, and when the file has a mistake. `bloonk nrepl` and `bloonk dev` have the messages `completions`, `lookup`, `complete`, `info`, `eldoc`, `ns-list` and `classpath` for that. The [guide](GUIDE.md#editors) says which editors work.
- Vim with fireplace can connect.
- Ask what a name does, in the REPL, with `bloonk eval` and on the website: `(doc reduce)` has the parameters, a short text and an example for each name of Clojure, its libraries and Bloonk. It also knows Blood: `(doc std.sys.Fs/read_text)`.
- Look for names: `(apropos "sort")`, `(find-doc "lazy")` and `(dir clojure.set)`.
- Complete names with the Tab key, in `bloonk repl` on macOS and on the website.

### Changed

- `(name :a/b)` is `"b"`, as in Clojure. Before, it was `"a/b"`. If your code needs both parts, use `namespace` too, or `(subs (str k) 1)`.
- When a library or one of its names is not there, the error lists the ones that are. For `(set/union a b)` with no `:require`, it says what to add.
- The error for a name that nobody defined in `(doc name)` says how to look for it.

### Fixed

- A `condp` with a long function and many tests cannot fill the program around a `sandbox` any more.
- `bloonk repl` works in a folder that has a new line in its name.
- On plain data, `(rem x -1)` and `(mod x -1)` are 0 for the smallest number too. Before, they failed.
- `(println (println 1))` shows `nil` for the inner call, and `(str (println 1))` is an empty text. Before, both showed `()` in a compiled program.
- On the website and in a `sandbox`, your function can have a name such as `whole'`. Before, it could take the place of code of Bloonk.
- A function of Clojure shows its own name as a value: `#<map-indexed>`, and not `#<bloonk.data.core_map_indexed>`.
- `[clojure.edn :refer [read-string]]` works. Before, Blood refused the call.
- The story after a failure goes through a `fn` that calls a function such as `group-by`. Before, it ended at the function around it.
- `(callers f)` does not list a local with the same name in a `for`, a `when-let`, a method and some other forms.
- `(source f)` and `(callers f)` find a function of a protocol and a function such as `->Circle`, and `callers` lists the methods for it. Before, they said that it is not defined.
- For code in a template of a macro, `(callers f)` shows the line of the template. Before, it showed `(bloonk-quote f)`.

## [0.34.0] - 2027-01-01

### Security

- Code from somebody else cannot bring a program that Bloonk runs. The programs that Bloonk builds, for macros and for the REPL, are in `~/.cache/bloonk` now, where only you can write. Before, they were in `.blood` of the project, and `bloonk check` in a strange folder could run a program that was there already.
- `bloonk repl` refuses a session folder that is a link. Before, a project could bring such a link, and the REPL removed all files in the folder behind it.

### Added

- Put a method into another file than its `defmulti` or its protocol: `(defmethod s/area :square [x] ..)`, `(extend-type s/Circle n/Named ..)`, `(extend-protocol s/Shape ..)`, and a `defrecord` with a protocol of another file. As in Clojure, only the files that the program needs count, and the file that loads later wins. It works in the REPL, in `bloonk dev`, in WebAssembly and in the story after a failure too. The [guide](GUIDE.md#methods-in-other-files) has the rules.
- Say that one tag is a kind of another one: `(derive ::circle ::shape)`. A method for `::shape` then works for `::circle` too, also in a vector such as `[::shape ::shape]`. `prefer-method` picks one of two, and `isa?`, `parents`, `ancestors`, `descendants` and `underive` are there. `(derive h :circle :shape)` changes a hierarchy of your own, from `make-hierarchy`. The [guide](GUIDE.md#tags-that-are-a-kind-of-other-tags) has the rules.
- Use `:default` and `:hierarchy` in `defmulti`: `(defmulti draw :kind :default ::other :hierarchy (atom (kinds)))`.
- Write `::circle` for `:app.main/circle`, and `::s/circle` with the short name of another file.
- Use `reify` for a value with methods: `(reify Shape (area [_] (* 3 r r)))`. Its code sees the locals around it, and it can print and use files, which a function value cannot. It works in the REPL, on the website, in WebAssembly and in a `sandbox` too. The [guide](GUIDE.md#a-value-with-methods) says what is different from Clojure.

### Changed

- `recur` in a method of a `defrecord` does not give the first value again, as in Clojure: write `(scale [this n] (recur (dec n)))`, and not `(recur this (dec n))`. `extend-type` and `extend-protocol` stay as they are: there, `recur` gives all values, in Clojure too.
- `(extend-type s/Circel ..)` and `(instance? s/Circel x)` with a wrong name are mistakes that `bloonk check` finds. Before, they did nothing, with no message.
- When a type has some methods of a protocol, a call of another one is a failure, as in Clojure. Before, the method of `Object` ran.
- Bloonk needs Blood 0.0.30 to build. The newest Blood refuses a project that asks for 0.0.28: run `blood update` first.
- When a needed `.bloonk` file is gone, `bloonk check` says so. Before, the old `.blood` file of it answered. If you want to keep only the Blood file, remove its first line.

### Faster

- A command on many files needs less time. For 20 files with 20 functions each, the first run needs 6 s of work in place of 28 s, and the next one 0.7 s in place of 4 s.
- A file with thousands of methods compiles. Before, 3,000 of them needed more than five minutes.

### Fixed

- Three files that need each other in a circle work. Before, `bloonk run` could say `type_mismatch` for right code.
- `bloonk test` runs only the tests of its file. Before, the tests of files that call it ran too.
- A protocol with 1,000 records works, and a `defmulti` with as many vectors as values. Before, the compiler stopped with no message.
- In a file with a `-` in its namespace, the story after a failure goes through the calls of other files, and `(source t/f)` and `(callers t/f)` find the function.
- Methods for `:x/y` and `:x-y` can stand in one file. Before, the second one was `defined twice`.
- A method of a `defrecord` can use a field in the `:or` of a parameter: `(scale [_ {:keys [n] :or {n r}}] ..)`.
- In a REPL, `(go-on)` works when a `def` holds a record. Before, it said `` `#` is not supported yet ``.
- After a mistake, the last good `.blood` files come back. Before, `FILE.blood` then had functions that do nothing, and `blood run` on it ended with no message. When a command is killed in its work, such a file stops the program.
- A renamed `.bloonk` file works at once. Before, the old `.blood` file was in the way: `declared in .. and ..`.

## [0.33.0] - 2026-12-31

### Added

- Use `:while` in `for` and `doseq`: `(for [x xs :while (< x 9) y ys] [x y])`. It ends the walk through the list before it, and the lists around it go on.
- `for` is lazy when one of its lists is: `(take 3 (for [x (range) :when (odd? x)] x))`, and `(take 3 (for [x [1 2] y (range)] [x y]))`. When all lists are whole, it works at once and gives a vector, as before. The [guide](GUIDE.md#lazy-sequences) has the rules.
- Use `halt-when`: `(into [] (halt-when neg?) [1 -2 3])` gives `-2`, and `(halt-when neg? f)` gives what `f` makes from the result so far and the item. It works in each place for a transducer. In `sequence`, `eduction`, a channel and `pipeline`, it only ends the items. The [guide](GUIDE.md#transducers) has the rules.

### Changed

- A `for` must start with a name and its list, as in Clojure. `(for [:when true] 1)`, `(for [] 1)`, `(for [x] 1)` and `(for (x xs) x)` are refused. `doseq` refuses a name with no value and bindings with no `[ ]` too.
- A `for` with a lazy sequence that ends gives a lazy sequence too, and not a vector. So `conj` puts a new item at its start. Write `(vec (for ..))` when you need a vector.
- The steps of a `pipeline` that stand in the call are one loop now, with no lists between them.
- In `sequence`, `eduction` and a channel, a transducer of your own gets no vector for the result so far, as in Clojure. `(count all)` fails there, and was always 0 before.

### Fixed

- `println` shows the first items of a sequence when only a later part of it has no end, such as `(mapcat (fn [x] (range)) (take-while (fn [x] (< x 2)) (range)))`. Before, it made 10,000,000 items first, and on the web page it was a failure.
- On the web page, a `for` or a `doseq` that prints over a list with no end and has no `:while` is a failure. Before, it ran for ever.
- A local with the name `conj` or `reduce` does not break `for` and `doseq` any more.
- In a layer, the parts of a `case` can give the same function twice as a value: `(case x 1 inc-it 2 inc-it 0)`. Before, Blood refused it with `duplicate_definition`.
- In `(into to xf xs)` and `(transduce xf conj to xs)`, a transducer of your own can look at the result so far. Before, it was always empty there, so `(if (< (count all) 2) ..)` was always true.
- `into` and `transduce` with a transducer that is a function value use less memory.
- `distinct` on a lazy sequence keeps only one `nil` and one `false`.
- One function can have more than 21 `go`, or 6 and more `pipeline`. Before, Blood refused it.
- On the web page, a `pipeline` with a transducer from a `let` waited for ever. Now it is an error with the reason.
- An error about a value that is not a function no longer shows a name such as `bloonk_part1`.

## [0.32.0] - 2026-12-31

### Added

- Give a channel a transducer: `(chan 10 (comp (filter odd?) (map inc)))`, also with a buffer such as `(a/sliding-buffer 1)`. Each value goes through the steps on its way in, as in `core.async`. When the steps stand in the call, they can use files and services. A failure of a step goes to the `>!` with the bad value, and then the channel is broken. The [guide](GUIDE.md#a-channel-with-a-transducer) has the rules.

### Fixed

- On the website, a `pipeline` can have each transducer, such as `(take-while f)` or `(partition-by f)`. Before, some of them failed there with `this function cannot run here`.

## [0.31.0] - 2026-12-31

### Added

- Use transducers: `(into [] (comp (map inc) (take 3)) (range))`, `transduce`, `sequence`, `eduction`, `completing` and `cat`. All list functions that make one in Clojure do it here, but `random-sample` and `halt-when`. When the steps stand in the call of `into` or `transduce`, the compiler makes one loop from them, with no lists between them. Then the steps can also print, read files and use services. The [guide](GUIDE.md#transducers) has the rules.
- End a `reduce` early with `reduced`, also on a list with no end.
- Use `dedupe` and `take-nth`, and `+`, `*`, `conj` and `comp` with no values.
- Give each transducer to `pipeline`, and not only `map`, `filter`, `remove`, `keep` and `mapcat`.

### Changed

- A call of a function value does not copy its arguments any more. So a `reduce` with a function value that adds to a vector or a map takes much less time: for 5,000 items 0.005 s in place of 0.34 s, and for 200,000 items 0.05 s.

### Fixed

- `(map (fn [n] (into [] (range n))) (range))` is lazy. Before, an `into` with a local in a `map` made all items at once, so a list with no end failed.
- A `nil` that stands in the code as the list of a `map`, a `filter` or a `reduce` is an empty list. Before, Blood refused `(map inc nil)`.
- In WebAssembly, a function that waits for a channel can use `(into to from)`.

## [0.30.0] - 2026-12-31

### Added

- See the real failure of a program that reads files or uses services. In the REPL and with `bloonk eval`, your program now writes down each answer that it gets from outside. So the story after a failure goes past these calls, `(at NAME CODE)` works after them, and `(go-on)` starts a call again without a second look at the file. Before, the story ended at the first such call with `needs more than plain data`. The [guide](GUIDE.md#why-did-it-fail) says how it works.
- See the call when the failure comes from outside: `(std.sys.Fs/read_text "orders.edn")` with the way to it.
- See a story after a stop in a program that uses files, a `provide` or an `Option`.
- Let a function with channels start again after a change.

### Changed

- `(go-on)` puts all back to where it was before the call that starts again: channels, other tasks, and which answers from outside are still to come. Before, they stayed as they were at the failure.

## [0.29.0] - 2026-12-31

### Added

- Ask at a failure, and go on. After a failure in the REPL or with `bloonk eval`, your program waits: `(at price CODE)` runs code inside of the call of `price`, with its names. After you repair the code, `(go-on)` starts only this call again, and the rest goes on from there. `(go-on VALUE)` puts a value in the place of the call that failed. The [guide](GUIDE.md#ask-at-the-failure-and-go-on) shows it.
- See the place and the values of a failure in a `go`, and not only the line that started it.

### Fixed

- A function with a parameter such as `[xs :- (Vec i64)]` has a story after a failure too. Before, the story ended at its call with `needs more than plain data`.

## [0.28.0] - 2026-12-31

### Added

- See why your code failed. After a failure or a stop, the REPL, `bloonk eval` and `bloonk test` show the call that failed with its values, the line of each function on the way, and the locals there. The [guide](GUIDE.md#why-did-it-fail) shows it, and says for which code this works.
- Ask the REPL about your code: `(source f)`, `(doc f)`, and `(callers f)`, which finds each use in all files of the package.
- Let `bloonk dev` run your tests. After you save a file, it runs the tests that need the changed code, and the next answer tells you when a test fails or passes again. `(run-tests)` shows the result. A question never waits for the tests.
- See both values of a failed `(is (= a b))` also for plain data.

### Changed

- `bloonk dev` runs tests without a question. If your tests change real files or use a network, give them a fake layer, such as `std.sys.MemFs`.
- A crash in the REPL shows no list of places in memory any more. Set `BLOOD_BACKTRACE=1` to see it.

### Fixed

- A change that breaks one file does not stop `bloonk test` and the REPL for another file that does not need it.

## [0.27.0] - 2026-12-31

### Added

- Keep your program alive while you write it: `bloonk dev FILE.bloonk` compiles each change of your files before you ask, and `bloonk eval FILE.bloonk '(f 1)'` answers from another terminal. A call takes about 0.02 seconds. An answer never comes from old code. The [guide](GUIDE.md#a-live-program) shows it.
- Install a plugin for Claude Code or Codex that teaches your agent to write, debug and check Bloonk code. The [README](README.md#for-coding-agents) shows how.

### Fixed

- `bloonk repl` and `bloonk check` accept a file that has only its `ns`. Before, they said `no matching definitions`.

## [0.26.0] - 2026-12-31

### Added

- Use lazy sequences: `lazy-seq`, `lazy-cat`, `iterate`, `cycle`, `(range)`, `(repeat x)`, `(repeatedly f)`, `doall` and `dorun`. `map`, `filter` and the other list functions make only the items that you need from them. The [guide](GUIDE.md#lazy-sequences) shows it.
- Use protocols and records: `defprotocol`, `defrecord`, `extend-type`, `extend-protocol`, `instance?`, `satisfies?` and `record?`. All methods must be in the file of their protocol. The [guide](GUIDE.md#protocols-and-records) says what is different from Clojure.

### Changed

- The names `defprotocol`, `defrecord`, `extend-type`, `extend-protocol`, `instance?`, `satisfies?`, `lazy-seq` and `lazy-cat` are forms now. If your code has a function or a local with one of these names, rename it.
- `map`, `filter` and `remove` on plain data give plain data, and not a `(Vec Val)`, because the result can be lazy. If you call a method of Blood on the result, such as `(.len (map f xs))`, write `mapv` or `filterv`, or give it a type: `(let [ys :- (Vec Val) (map f xs)] ..)`.

## [0.25.2] - 2026-12-31

### Fixed

- Bloonk code inside a Blood file can print when the package `bloonk` comes from Git. Before, Blood refused it, and no right in your `package.blood` helped. Add the package again: `blood pkg remove bloonk`, then `blood pkg add github:esshka/bloonk@lib-v0.25.2 --caps Stdio`.

## [0.25.1] - 2026-12-31

### Changed

- Bloonk needs Blood 0.0.28 now. Run `blood update`. If your `package.blood` has a `toolchain`, set it to `"0.0.28"`, because Blood refuses a version before 0.0.26 there.
- A package with a `defmodel` needs `verify` in its `deps`, because Blood does not take it from `test_deps` any more. Run `blood pkg remove verify --test` and `blood pkg add verify`.

## [0.25.0] - 2026-12-31

### Added

- Run code that you do not trust with `sandbox`: it comes as text, has a limit for its steps and its memory, and can do only what your program answers. The [guide](GUIDE.md#a-sandbox-for-code-that-you-do-not-trust) shows how.
- Use algebraic effects in a sandbox and on the website: `(perform :name value)`, and `(handle body (:name [value k] ..))`, where `k` is the rest of the program.

## [0.24.0] - 2026-12-30

### Added

- Write functions with more than one list of parameters: `(defn f ([a] ..) ([a b & more] ..))`. It works for `defn`, `fn` and `defmacro`, and each list can have its own types. In Blood, they are the functions `f_1` and `f_more`. The [guide](GUIDE.md#parameters-and-patterns) shows it.
- Use `defmulti` and `defmethod`. All methods must be in one file. The [guide](GUIDE.md#methods) says what is different from Clojure.
- Use `letfn`, `doto` and `format`.
- Send each value of a channel to more than one reader with `mult`, `tap` and `untap`, or by its topic with `pub`, `sub` and `unsub`. The [guide](GUIDE.md#more-functions-for-channels) shows them.

### Changed

- The names `defmulti`, `defmethod`, `letfn` and `doto` are forms now. If your code has a function or a local with one of these names, rename it.

### Fixed

- A function that only passes its value to a function with a type, such as `(defn g [n :- i64] ..) (defn f [x] (g x))`, works in a file with no `main` too. Before, Blood refused some of these files with "expected `i64`, found `bloonk.data.Held`".

## [0.23.1] - 2026-12-30

### Fixed

- A Blood file can name plain data, such as `bloonk.data.Bad`, next to a `.bloonk` file that has only types. Before, the first command on such a package failed with "`bloonk.data.Bad` is not bound".

## [0.23.0] - 2026-12-30

### Added

- Write Bloonk code inside a Blood file: put it in the text of a function with `@derive(bloonk.Code)`. Blood compiles it during its own build, checks its types, and needs no other tool. The [guide](GUIDE.md#bloonk-inside-a-blood-file) shows how.

### Changed

- Names that start with `bloonk_session` are for the REPL. Before, it used the namespace `bloonk.session`.

## [0.22.0] - 2026-12-30

### Changed

- An atom shares its parts, as a ref does. A `swap!` on a big value copies only a small part of it, also with your own functions, and `(get @a k)`, `(get-in @a ks)`, `(contains? @a k)` and `(count @a)` copy nothing else. A read does not wait for a `swap!` of another task any more, and gets the value from before it.
- A map with more than 8 entries in an atom does not keep the order of its keys any more. Clojure does not promise an order there. If you need one, sort the keys.
- `alter` and `swap!` copy only a small part also with a function from another file. For this, a file with no `main` gets some more functions in its Blood file.

## [0.21.0] - 2026-12-30

### Added

- Use more functions for channels: `offer!`, `poll!`, `put!`, `pipe`, `merge`, `into`, `to-chan!`, `onto-chan!`, `pipeline`, `pipeline-blocking`, `sliding-buffer` and `dropping-buffer`. The [guide](GUIDE.md#more-functions-for-channels) shows them.
- Use `go` and channels in the REPL of the website, and in programs for WebAssembly. The tasks share one thread there. The [guide](GUIDE.md#webassembly) says what is different.
- Call functions up to 10,000 deep in the REPL of the website. Before, the depth was different in each browser.

### Changed

- When you take the result of a `go` that failed, you get its failure: `(try (<! (go (throw (ex-info "no" {})))) (catch Exception e ..))`. Before, you got `nil`, and the function failed at its end.

## [0.20.0] - 2026-12-30

### Added

- Change values together with `ref`, `dosync`, `alter` and `ref-set`, as in Clojure. After a failure all refs have their old values, and no other task sees half of a transaction. A change of a big value in a ref copies only a small part of it, also with your own functions in `alter`. The [guide](GUIDE.md#transactions) says what is different from Clojure.

### Fixed

- An `update` in the code of another `update` gave a wrong value, and no error: `(update m :a (fn [_] (update m :b inc)))` changed `:b` from the value of `:a`. This was so since 0.18.0.

## [0.19.0] - 2026-12-30

### Added

- Send values between tasks with channels, as in `clojure.core.async`: `chan`, `go`, `go-loop`, `thread`, `>!`, `<!`, `close!`, `timeout` and `alts!`. A `go` ends with its function, and when all tasks wait for each other, you get a failure and not a program that hangs. The [guide](GUIDE.md#channels) says what is different from Clojure.

### Fixed

- A plain number takes its type from the other side also when that is an `if` or a `cond` with a typed and a plain branch: `(< (if a y 6) (* 2 (do 15)))` with `y :- u64`. Before, Blood refused such code.

## [0.18.0] - 2026-12-30

### Added

- Use about 160 functions of Clojure, such as `range`, `into`, `sort-by`, `take`, `some`, `every?`, `group-by`, `partition`, `update`, `get-in` and `merge`. Before, there were 53. The [guide](GUIDE.md#functions-and-macros-of-clojure) has the list.
- Use more macros of Clojure: `for`, `when-not`, `if-not`, `if-some`, `when-some`, `condp`, `dotimes`, `as->`, `some->`, `some->>`, `cond->`, `cond->>` and `comment`.
- Give `map` more than one list, and `reduce` no start value: `(map + xs ys)` and `(reduce + xs)`.
- Use `pos?`, `even?`, `max` and others on typed numbers in a contract: `:pre [(pos? n)]`.

### Changed

- The names of the new macros are not free for your own functions, macros and locals. If you have a function `for` or `comment`, give it another name.
- `(assoc m k (inc (get m k 0)))` in a loop changes the map in place. Before, it made a copy for each item. In a test with 20,000 items and 1,000 keys, the time went from 0.4 s to less than 0.03 s.
- Functions of Clojure such as `first`, `empty?` and `vector?` do not copy their values any more, so they are fast on long lists.

## [0.17.0] - 2026-12-30

### Added

- Use `clojure.string`: `split`, `join`, `replace`, `trim`, `upper-case` and the others, with patterns such as `#",\s*"`. The [guide](GUIDE.md#text) says what a pattern can have.
- Take values apart with `{a :a}`, `:or` and `:as`: `{:keys [host port] :or {port 80} :as all}` and `[a & more :as all]`.
- Give a `fn` a name, so that it can call itself: `(fn down [n] ..)`.
- Write sets in code: `#{1 2}`, with `set`, `disj` and `set?`.
- Compare more than two values: `(< 0 x 10)` and `(= a b c)`.

### Fixed

- A vector as a function fails when it does not have the place: `([1 2] 5)`. Before, it gave `nil`. A vector and a set take only one value there, as in Clojure.

## [0.16.0] - 2026-12-30

### Added

- Build a program for WebAssembly with `bloonk build FILE.bloonk --target wasm`. The [guide](GUIDE.md#webassembly) shows how to run it in a web page.
- Try Bloonk in your browser: the [website](https://esshka.github.io/bloonk/#repl) has a REPL for plain data.

## [0.15.0] - 2026-12-29

### Added

- Run code from your editor with `bloonk nrepl`, a server for tools that know nREPL, such as Calva. The [guide](GUIDE.md#editors) shows how to connect.
- A REPL takes the `ns` form of its own file again, for example with a new `:require`.

## [0.14.0] - 2026-12-29

### Changed

- In a REPL, a simple line such as `(f 1 2)` runs at once, with no compiler. Before, each line took about half a second. The [guide](GUIDE.md#the-repl) says which lines are simple.

### Fixed

- `(quot -2.0 4)` on plain data gives `0.0`, and `(- 0.0)` gives `-0.0`, as in Clojure.

## [0.13.0] - 2026-12-29

### Added

- Run code line by line with `bloonk repl`, or `bloonk repl FILE.bloonk` for the code of a file. Functions and values stay until you leave, also when the program crashes. `:reload` reads the file again.

## [0.12.0] - 2026-12-29

### Added

- Use an earlier value in a later one of the same `loop`, as in Clojure: `(loop [n (count xs) left n] ..)`.
- Check the core with random whole programs: structs, enums, failures, services, layers, tasks, and two files that use each other. Each one runs in Bloonk and in real Clojure.

### Changed

- A variant with a `-` in its name has the same name as plain data: `Some-Thing` is `:Some-Thing`. Before, it was `:Some_Thing`. If you saved such data as EDN, change the names in it.
- `[]`, `{}` and `Option/None` with nothing around them that tells their type are plain data everywhere, and not only in `let`.

### Fixed

- `(assoc (f) :a (g))` on a struct calls `f` first, as in Clojure. Before, it called `g` first. `contains?` on a typed vector had the same mistake.
- Plain data goes into the fields of an enum, and of types from another file, through a check. Before, Blood refused such a program.
- Function values work in a service function that gives a `str`.
- `(reduce (fn [xs x] ..) [] xs)` works: the first name of the function can be the name of the list.
- Accept many numbers and empty literals in blocks that were refused before, such as `(println (if-let [x v] 1 2))`, `(count {})` and `(if a (Option/Some 1) Option/None)`.

## [0.11.0] - 2026-12-29

### Added

- Run work at the same time with `pmap`, `pvalues`, `race` and `with-timeout`, and wait with `Thread/sleep`. `main` and tests get the threads by themselves.
- Check the core of Bloonk: a proved model for commands at the same time, random programs against real Clojure, and laws for the compiler and the runtime. The README has the list.

### Changed

- `str` and `println` show typed vectors, maps and options as Clojure does: `(println [1 2])` prints `[1 2]`. Before, it was `[1, 2]`.
- A file with no `package.blood` next to it or above it gets a clear message, and nothing is written.
- `(catch ExceptionInfo {:keys [..]} ..)` is refused. Write a name, and use `ex-message` and `ex-data`.
- For your own Blood code: the field `data` of `bloonk.data.Bad` is `bloonk.data.Kept` now. `bloonk.data.kept` gives the value.

### Fixed

- Commands at the same time on one package wait for each other. Before, they could show false errors, or run a program that did nothing.
- Files that need each other can use functions without types.
- `(get xs 0 x)` keeps `x` as it is. Before, it failed when `x` was plain data of another kind, also when nobody needed it.
- Accept many literals that were refused before, such as `(do [1 2] 3)`, `(inc (let [a 1] 10))`, `(- -3)`, a `loop` as an argument, and `[1 2]` for a type parameter.
- An empty list in a template, `` `() ``, does not stop the compiler any more.
- Refuse a variant that is there twice, a wrong type name such as `.push`, and `(mut x)` inside a vector, with a clear message.
- Use the types and functions of a namespace with a `-` or a word of Blood in its name, such as `my-app.test`.

## [0.10.0] - 2026-12-29

### Added

- Handle a failure with `try`, `catch` and `finally`, and read it with `ex-message` and `ex-data`.
- Throw your own types: `(throw (Full {:seats 9}))`. The function says it with `{:fails [Full]}`.
- Catch the failures of Blood, with their fields: `(catch std.sys.IoError {:keys [path]} ..)`.
- Test a failure with `(is (thrown? Exception ..))`.
- Use the fields of a struct from Blood or from another file, with no `let` before it.

### Changed

- `(throw (ex-info "text" {:a 1}))` keeps its data. Before, the data was lost.
- `try`, `catch` and `finally` are built-in names now. Rename a function or a value of yours that has one of these names.
- For your own Blood code: `bloonk.data.Bad` has the field `data` now. Make one with `bloonk.data.bad("text")`.

### Fixed

- Call a function of another file whose name is a word of Blood, such as `copy` or `test`, with plain data.

## [0.9.0] - 2026-12-29

### Added

- Define what a program asks from outside with `defservice`, answer it with `deflayer`, and choose the answer with `provide`. Tests can now use code that needs files, the clock or `println`.
- Keep a value that changes in a layer: `atom`, `@a`, `swap!` and `reset!`.
- Clean up with `defer`, and undo with `errdefer`.

### Changed

- A test that uses the outside world without `provide` gets an error that shows what to write.
- `defservice`, `deflayer`, `provide`, `defer` and `errdefer` are built-in names now. Rename a function or a value of yours that has one of these names.

### Fixed

- Translate a file before all files that need it. Before, a package could fail when two files needed the same third one.
- Use a variant of an enum from `:refer`, such as `Shape/Circle`.

## [0.8.0] - 2026-12-29

### Added

- Take values apart in parameters, `let`, `fn` and `doseq`: `{:keys [a b]}`, `[a b]` and `[a & more]`.
- Use `& more` in `defn`, also with a type: `[& xs :- (Vec i64)]`. `(defn main [& args] ..)` gets the arguments of the program.
- Use `if-let`, `when-let`, `case` and `doseq`.
- Use macros from another file, with `(t/unless ..)` or with `:refer`.
- Use `:refer [a b]` in `:require`, for functions, types and macros.

### Changed

- Translate and check all `.bloonk` files that a file needs, with one command. Before, you had to run `bloonk check` on each one.
- `if-let`, `when-let`, `case` and `doseq` are built-in names now. Rename a function or a value of yours that has one of these names.

## [0.7.0] - 2026-12-29

### Added

- Write your own macros with `defmacro`, `` ` ``, `~`, `~@`, `'` and names such as `x#`. A macro can use the functions of its file, and can make functions, types and tests.
- Use `list`, `first`, `second`, `rest`, `next`, `cons`, `concat`, `empty?`, `vec`, `symbol`, `name`, `seq?`, `vector?`, `map?`, `symbol?`, `keyword?` and `string?`.
- Stop with a text of your own: `(throw (ex-info "what is wrong" {}))`.
- Use `& more` as the last parameter of `fn`.
- Match on a symbol, such as `'a`.

### Changed

- `list`, `first`, `name` and the other new functions are built in now. Your own function with such a name still wins in its file.

### Fixed

- Compare a typed value with `nil`: `(= 5 nil)` is `false`. Before, Blood refused it.

## [0.6.0] - 2026-12-29

### Added

- Use functions as values: store them, pass them, and return them, with `fn`, `#( )`, or the name of a function.
- Use `partial`, `comp` and `apply`.
- Call what an expression gives, such as `((adder 1) 2)` and `({:a 1} :a)`.
- Write types in `fn`: `(fn [x :- i64] :- str ..)`.

### Changed

- Show a typed vector of plain data as Clojure does, `[1 2]`, and not as `[1, 2]`.

## [0.5.0] - 2026-12-29

### Added

- Leave out the type of a parameter or a result. The value is then plain data (`Val`), and its kind is known only when the program runs.
- Use keywords and `nil` as values, `{:a 1}`, and vectors with mixed items such as `[1 "a" :b]`.
- Write EDN with `pr-str`, and read it with `clojure.edn/read-string`.
- Use `contains?`, `dissoc`, `keys`, `vals`, `nil?` and `(:key m default)`.
- Derive `Data` for a struct, an enum or a type with a rule. It can then become a map, and a map can become the type.
- Match on plain data: `nil`, `:red`, `1`, `"a"` and `(Val/Int n)`.
- Show what is wrong with the data when `main` or a test fails, for example ``:age: wanted a whole number, found `"old"` ``.
- Add the website, the guide and the MIT license.

### Changed

- `main` needs no return type.
- An empty `[]` or `{}` in `let` is plain data. Before, Blood refused it. Write `(let [xs :- (Vec i64) []] ..)` for a typed one.
- `Val` is a built-in type name. Rename your type if it has this name.

### Fixed

- Use `count`, `get` and methods in `:pre` and `:post`. Before, Bloonk wrote wrong Blood code for them.

## [0.4.0] - 2026-12-29

### Added

- Write `defmodel`: Blood's `verify` package visits every state, and a failure shows each step to the bad state.
- Check a broken twin for each safety switch of a model. Bloonk refuses a switch or a rule that does nothing.
- Write `defproperty`: Bloonk tries random values, and shows the values when the rule is wrong.

## [0.3.0] - 2026-12-29

### Added

- Write `defstruct`, `defenum`, and `deftype` with a rule such as `(<= % 100)`.
- Use `match`. Blood refuses a missing case.
- Mark a struct with `{:linear true}`. Blood then refuses a program that does not close it.
- Use vectors and maps with `conj`, `assoc`, `get`, `count`, `map`, `filter`, `reduce`, `fn` and `#( )`.
- Use type parameters with `{:types [T]}`.

## [0.2.0] - 2026-12-29

### Added

- Call Blood code with no extra work: Bloonk reads the signatures, and adds `move`, `.clone()` and `?`.
- Use short names with `(:require [std.text :as t])`, methods with `(.trim s)`, and fields with `(.-name user)`.
- Use `println`. `main` gets its `:needs` and `:fails` from its calls.

## [0.1.0] - 2026-12-29

### Added

- Compile Clojure syntax to Blood source with `bloonk check`, `test`, `run` and `build`.
- Use `ns`, `defn`, `let`, `if`, `do`, `loop`, `recur`, `when`, `cond`, `->`, `->>`, `deftest` and `is`.
- Write contracts with `:pre` and `:post`.
- Show each error of Blood at the line of the `.bloonk` file.

[Unreleased]: https://github.com/esshka/bloonk/compare/v0.38.0...HEAD
[0.38.0]: https://github.com/esshka/bloonk/compare/v0.37.0...v0.38.0
[0.37.0]: https://github.com/esshka/bloonk/compare/v0.36.0...v0.37.0
[0.36.0]: https://github.com/esshka/bloonk/compare/v0.35.0...v0.36.0
[0.35.0]: https://github.com/esshka/bloonk/compare/v0.34.0...v0.35.0
[0.34.0]: https://github.com/esshka/bloonk/compare/v0.33.0...v0.34.0
[0.33.0]: https://github.com/esshka/bloonk/compare/v0.32.0...v0.33.0
[0.32.0]: https://github.com/esshka/bloonk/compare/v0.31.0...v0.32.0
[0.31.0]: https://github.com/esshka/bloonk/compare/v0.30.0...v0.31.0
[0.30.0]: https://github.com/esshka/bloonk/compare/v0.29.0...v0.30.0
[0.29.0]: https://github.com/esshka/bloonk/compare/v0.28.0...v0.29.0
[0.28.0]: https://github.com/esshka/bloonk/compare/v0.27.0...v0.28.0
[0.27.0]: https://github.com/esshka/bloonk/compare/v0.26.0...v0.27.0
[0.26.0]: https://github.com/esshka/bloonk/compare/v0.25.2...v0.26.0
[0.25.2]: https://github.com/esshka/bloonk/compare/v0.25.1...v0.25.2
[0.25.1]: https://github.com/esshka/bloonk/compare/v0.25.0...v0.25.1
[0.25.0]: https://github.com/esshka/bloonk/compare/v0.24.0...v0.25.0
[0.24.0]: https://github.com/esshka/bloonk/compare/v0.23.1...v0.24.0
[0.23.1]: https://github.com/esshka/bloonk/compare/v0.23.0...v0.23.1
[0.23.0]: https://github.com/esshka/bloonk/compare/v0.22.0...v0.23.0
[0.22.0]: https://github.com/esshka/bloonk/compare/v0.21.0...v0.22.0
[0.21.0]: https://github.com/esshka/bloonk/compare/v0.20.0...v0.21.0
[0.20.0]: https://github.com/esshka/bloonk/compare/v0.19.0...v0.20.0
[0.19.0]: https://github.com/esshka/bloonk/compare/v0.18.0...v0.19.0
[0.18.0]: https://github.com/esshka/bloonk/compare/v0.17.0...v0.18.0
[0.17.0]: https://github.com/esshka/bloonk/compare/v0.16.0...v0.17.0
[0.16.0]: https://github.com/esshka/bloonk/compare/v0.15.0...v0.16.0
[0.15.0]: https://github.com/esshka/bloonk/compare/v0.14.0...v0.15.0
[0.14.0]: https://github.com/esshka/bloonk/compare/v0.13.0...v0.14.0
[0.13.0]: https://github.com/esshka/bloonk/compare/v0.12.0...v0.13.0
[0.12.0]: https://github.com/esshka/bloonk/compare/v0.11.0...v0.12.0
[0.11.0]: https://github.com/esshka/bloonk/compare/v0.10.0...v0.11.0
[0.10.0]: https://github.com/esshka/bloonk/compare/v0.9.0...v0.10.0
[0.9.0]: https://github.com/esshka/bloonk/compare/v0.8.0...v0.9.0
[0.8.0]: https://github.com/esshka/bloonk/compare/v0.7.0...v0.8.0
[0.7.0]: https://github.com/esshka/bloonk/compare/v0.6.0...v0.7.0
[0.6.0]: https://github.com/esshka/bloonk/compare/v0.5.0...v0.6.0
[0.5.0]: https://github.com/esshka/bloonk/compare/v0.4.0...v0.5.0
[0.4.0]: https://github.com/esshka/bloonk/compare/v0.3.0...v0.4.0
[0.3.0]: https://github.com/esshka/bloonk/compare/v0.2.0...v0.3.0
[0.2.0]: https://github.com/esshka/bloonk/compare/v0.1.0...v0.2.0
[0.1.0]: https://github.com/esshka/bloonk/releases/tag/v0.1.0
