---
name: bloonk-repl-driven-dev
description: "Load this FIRST for all work on Bloonk (`.bloonk` files): write, change, debug or explore code, start a project, port Clojure code. It shows the way to work: keep the program alive with `bloonk dev`, ask it with `bloonk eval`, and grow the code one small function at a time from real data. Also for: a failed test, a wrong value, an old answer, `bloonk repl`, `bloonk nrepl`, `.nrepl-port`, hot reload."
---

# REPL-driven development with Bloonk

Bloonk is Clojure syntax that compiles to Blood. Work as Clojure people do: the program is alive while you write it, and you talk to it.

**Do not write a whole file and then look what happens. Write one function, ask it with real data, and look at the value.** A question takes 0.02 to 0.5 seconds, so a guess is always slower than a question. This is also the way to learn what Bloonk has: it is not all of Clojure, and the REPL tells you at once.

Two more skills: `bloonk-language` has the forms, and what is not like Clojure. `bloonk-verify` has tests, contracts, proofs, and the messages.

## Start the live program

1. Go to the folder with `package.blood`. A new project needs two files: `package.blood` with `Package { name: "shop" }`, and `main.bloonk` with `(ns shop.main)`. That is enough to start.
2. Run `bloonk dev main.bloonk` **as a background task** of your tool, and keep it. Without such tasks: `nohup bloonk dev main.bloonk > /dev/null 2>&1 &`.
3. Ask:

```sh
bloonk eval main.bloonk '(+ 1 2)'
```

The first answer takes 5 seconds in a new folder, and more on a busy computer. After that the server compiles your files before you ask.

- Does a person want to see what you do? Start `bloonk dev --page main.bloonk`, and give the person the address `http://127.0.0.1:..` from its output. This page shows the functions, the values and your questions, and nobody can run code from it. The address has a secret key, so give it only to this person.
- Is there a `.nrepl-port` file already? Then a server runs, maybe from a person: ask it, and do not start a second one. "The server is gone" means that the file is old: start a new one.
- A server from `bloonk nrepl` does not look at your files. Then the answers can come from old code, so start `bloonk dev`.
- `bloonk` does not know `dev`? Then it is older than this skill: tell the user. `bloonk` is not there at all? Ask before you install it: https://github.com/esshka/bloonk#get-started
- Stop the server that **you** started when the work is done. Leave the one of a person alone.

## The loop

**1. Data first.** Keep a real example in the live program. All later questions use it.

```sh
bloonk eval main.bloonk <<'END'
(def orders [{:who "Ann" :items [{:cents 300 :n 2}]}
             {:who "Bo"  :items []}
             {:who "Ann" :items [{:cents 50 :n 1}]}])
END
```

**2. Grow the expression from the inside.** Look at each step, before you give it a name.

```sh
bloonk eval main.bloonk '(:items (first orders))'                        # [{:cents 300, :n 2}]
bloonk eval main.bloonk '(map (fn [i] (* (:cents i) (:n i))) (:items (first orders)))'     # [600]
```

**3. Put it into the file as a function.** Use your normal edit tool. You need no reload: each question gets the code that is in the files now.

```clojure
(defn total [order]
  (reduce + 0 (map (fn [i] (* (:cents i) (:n i))) (:items order))))
```

**4. Ask the function**: the example, and then the edges, in one question.

```sh
bloonk eval main.bloonk '(map total orders)'                             # [600 0 50]
bloonk eval main.bloonk '[(total {}) (total nil)]'                       # [0 0]
bloonk eval main.bloonk '(total {:items [{:cents "300" :n 1}]})'         # failed: wanted a number, found `"300"`
```

**5. Keep the answers that are right as a test**, in the same file. A question is gone after you asked it, and a test stays.

```clojure
(deftest totals
  (is (= (total {:items [{:cents 300 :n 2}]}) 600))
  (is (= (total {}) 0)))
```

**6. The next function.** Build it on the one that works now. When the shape of the data is clear, add types and contracts (skill `bloonk-verify`), and ask the same questions again.

The tests run by themselves after each save, in all files that need the changed code. You do not wait for them: the next answer has a line such as ``a test fails in `main.bloonk`: totals``, and later `pass again`. So a line about a file that you did not touch means that your change broke it. `(run-tests)` shows the result with the values:

```text
$ bloonk eval main.bloonk '(run-tests)'
FAILED totals, main.bloonk:12
600 != 500
{:pass 1, :fail 1}
```

Do you know all of the code already, as in a short port? Then ask the live program only about the forms that you are not sure of, write the file, and ask its functions.

**Change old code the same way**: call the function with real data first, and see what it does now. Then change it, and ask the same question. The two answers show what your change did.

## Long code, output, and time

- Take `<<'END'` for code with a `'` or with many lines. The shell changes nothing in it.
- A text can have many forms. Each one shows its value, and after a failure the rest does not run.
- The value goes to stdout, after all that the code prints. Mistakes go to stderr.
- Exit code: 0 good, 1 the code failed or was refused, 2 no server, 3 stopped by `--timeout`.
- Code that does not end is stopped after 60 seconds, or `--timeout 5`. Your values stay.
- A call with plain data takes 0.02 seconds. A line with `let`, `fn`, a type or a macro takes about 0.5, because Blood compiles it.

## What the live program has

| After this | You get |
|---|---|
| you save a file, this one or another one | the new code, with the next question |
| the file has a mistake | the mistake, and **no** answer from old code |
| `(def x ..)` | `x` stays, also after a save and after a crash |
| you change the fields of a type | an old `x` of this type fails: `def` it again |
| you send a `defn` | it hides the one of the file, until the next save of the file |
| the code stops the program (`blood trap`) | a new program with the same values and functions |
| the server ends | nothing. Only files stay |

So write functions into the file. Send a `defn` only to try another version, and remember that nobody else has it.

## Find a mistake

Do not read the code again and again, and do not put `println` into it: that changes the signature of the function and of all its callers. Ask.

**A failure tells you where and why.** Read it from the top: the call that failed with its code and its values, and then each function on the way with its locals.

```text
$ bloonk eval main.bloonk '(vec (report orders))'
failed: a number cannot be divided by zero
  (/ (:total item) (:count item)) is (/ 5 0)
  at price, main.bloonk:4
      item = {:total 5, :count 0}
  at map, item 2 of 2
  at report, main.bloonk:7
      items = [{:total 10, :count 2} {:total 5, :count 0}]
  at repl:1
```

So here the code of `price` is right, and the second item is not: go up until you see who made this value.

**Now the program waits there, so ask it.** `(at NAME CODE)` runs code inside of a call from the story, with its names. Do not copy the data into a new question:

```sh
bloonk eval main.bloonk '(total {:items [{:cents "300" :n 2}]})'         # failed: wanted a number, found `"300"`
bloonk eval main.bloonk '(at fn i)'                                      # {:cents "300", :n 2}
bloonk eval main.bloonk '(at total (count (:items order)))'              # 1
bloonk eval main.bloonk '(go-on 600)'                                    # 600
```

1. `(at price)` gives all names there with their full values, and the story cuts long ones. `fn` is a function with no name, and `repl` is the line itself.
2. Repair the function in the file. Try it on the data of the failure, before anything else: `(at report (price (second items)))` calls the new `price`.
3. `(go-on)` starts the changed call again, and the rest goes on from there. The next failure waits in the same way. Take it when a new run of your line would cost something: it sends a request again, writes a file twice, or reads a file that is another one now. When the data in the file was wrong, and not the code, repair the file and ask your line again: `(go-on)` gets the old text.
4. `(go-on 0)` uses a value in place of the call that failed. Take it to see **all** problems of the data before you repair the first one.
5. Then ask your line again. What ran before the failure has its values from the old code, so only a new run shows what your code does now.

**Files and services are no problem here.** The program remembers what it got from them, so the story ends at the real failure, and `(go-on)` reads and writes nothing again. Do not make fake data because a function reads a file: call it as it is.

`needs more than plain data` means that nobody knows the answer of this call: it is a new question after a change, such as another file or a file to write, or its answer is no data, such as an open file. The program waits before it. Get the value yourself, and go on: `(def text (std.sys.Fs/read_text "orders.edn"))`, and then `(go-on text)`.

**Two ideas for the repair? Do not put one after the other into the file.** Keep each one as a draft, and look at all of them on the same data:

```sh
bloonk eval main.bloonk '(draft total [order] (reduce (fn [sum i] (+ sum (* (:cents i) (:n i)))) 0 (:items order)))'  # draft 1 of total
bloonk eval main.bloonk '(draft total [order] (count (:items order)))'   # draft 2 of total
bloonk eval main.bloonk '(compare-drafts (map total orders))'            # 2     [1 0 1]
bloonk eval main.bloonk '(keep-draft total 1)'                           # draft 1 of total is in main.bloonk
```

The line `file` is the code of now, and the other lines are the drafts. After a failure, `(compare-drafts)` takes the line that failed, with its data. Only the code of the file reads and writes: a draft gets the same answers from outside, so you can compare code that writes a file or sends a request. `stops at a new question` means that the draft asks for something else, and nobody asked it. `(drafts)` shows all, `(drop-drafts total)` forgets them. After `keep-draft`, read the file again before you edit it.

**Before you change a function, ask who uses it**: `(callers price)` gives each use in all files, with its line. `(source t/price)` and `(doc price)` show the code and the parameters.

**Before you use a function of Clojure, ask what it does here**: `(doc reduce)` has its parameters and an example, and `(apropos "sort")` finds names. It is faster than a guess that fails:

```sh
bloonk eval main.bloonk '(doc group-by)'                                 # clojure.core/group-by
bloonk eval main.bloonk '(apropos "group")'                              # (clojure.core/group-by)
```

**A wrong value with no failure** needs questions:

1. Call the function with the data that goes wrong. `def` this data.
2. Send its inner parts with this data, from the inside out. The first part with a wrong value is the place.
3. When the part needs many locals, throw them. Send this version, and do not write it into the file:

```clojure
(defn total [order]
  (let [sums (map (fn [i] (* (:cents i) (:n i))) (:items order))]
    (throw (ex-info "look" {:sums sums :order order}))))
```

A call then says `failed: look {:sums [600], :order ..}`. The next save of the file brings the real one back.

## Read the answer

| You see | It means |
|---|---|
| ``failed: wanted a number, found `"a"` `` | a failure when it ran, as an exception in Clojure |
| `[check] rejected ..`, `[bloonk] ..` | the code was refused, and this form did not run |
| `unreachable_catch_arm` next to another message | skip it: it comes from the code around your line, and goes away with the other one |
| `unbound_name: re_find` | Bloonk does not have this function. Look for another one with `(apropos "part")`. `bloonk-language` has a table with other ways |
| `blood trap: .. at main.blood:23` | the program stopped, and starts again. The line is one of a copy, and not of your file. The lines under it have the right place |

`another command works on this package, so this one waits` is no mistake: `bloonk dev` compiles your last save, and your command goes on after it.

## Rules of the live program

- `def` works here, and not in a file. In a file, a constant is `(defn limit [] 10)`.
- `def` keeps plain data and types with `{:derive [Data]}`: `(def ann :- User (User {:name "Ann" :age 41}))`. It keeps no functions, atoms, refs or channels.
- A `deftest` must be in the file. `(run-tests)` runs the tests of the file that you name in `bloonk eval`.
- A test that runs by itself can also be stopped by your next question, and start again. So it must not change real files: use `std.sys.MemFs`.
- The code has the **real** files, clock and output. For a try that writes nothing: `(provide [std.sys.MemFs] ..)`.
- `*1`, `time`, `macroexpand` and `eval` are not there. To see what a macro makes, call it.
- Each file has a REPL of its own: `bloonk eval lib/prices.bloonk '(price ..)'`. A `def` is only in the REPL of its file.
- One question runs at a time, so do not send them side by side.
- The code runs with the rights of the user. Send only code that you or the user wrote. For other code there is `sandbox`.

## The end

The live program is for finding out. It is not the proof: it has values and functions that no file has. Before you say "done", do the list at the end of `bloonk-verify`: `bloonk test` for each file with tests, `bloonk check` for the others, and one real run.
