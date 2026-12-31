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

Run `bloonk test main.bloonk` after each function or two, and not only at the end: it takes 3 seconds, and it sees the file as others will see it.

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

1. Call the function with the data that goes wrong. `def` this data.
2. Send its inner parts with this data, from the inside out. The first part with a wrong value is the place.
3. When the part needs many locals, throw them. Send this version, and do not write it into the file:

```clojure
(defn total [order]
  (let [sums (map (fn [i] (* (:cents i) (:n i))) (:items order))]
    (throw (ex-info "look" {:sums sums :order order}))))
```

A call then says `failed: look {:sums [600], :order ..}`. The next save of the file brings the real one back.

A failed `is` shows only its line, and not the two values. Send the left side of its `=`, and you see the value.

## Read the answer

| You see | It means |
|---|---|
| ``failed: wanted a number, found `"a"` `` | a failure when it ran, as an exception in Clojure |
| `[check] rejected ..`, `[bloonk] ..` | the code was refused, and this form did not run |
| `unreachable_catch_arm` next to another message | skip it: it comes from the code around your line, and goes away with the other one |
| `unbound_name: re_find` | Bloonk does not have this function. `bloonk-language` has a table with other ways |
| `blood trap: .. at main.blood:23` | the program stopped. The line is one of a copy, and not of your file. Put the call into a `deftest`, and `bloonk test` shows the line of the `.bloonk` file |

`another command works on this package, so this one waits` is no mistake: `bloonk dev` compiles your last save, and your command goes on after it.

## Rules of the live program

- `def` works here, and not in a file. In a file, a constant is `(defn limit [] 10)`.
- `def` keeps plain data and types with `{:derive [Data]}`: `(def ann :- User (User {:name "Ann" :age 41}))`. It keeps no functions, atoms, refs or channels.
- `deftest` does not run here: use `bloonk test`.
- The code has the **real** files, clock and output. For a try that writes nothing: `(provide [std.sys.MemFs] ..)`.
- `*1`, `doc`, `source`, `time`, `macroexpand` and `eval` are not there. To see what a macro makes, call it.
- Each file has a REPL of its own: `bloonk eval lib/prices.bloonk '(price ..)'`. A `def` is only in the REPL of its file.
- One question runs at a time, so do not send them side by side.
- The code runs with the rights of the user. Send only code that you or the user wrote. For other code there is `sandbox`.

## The end

The live program is for finding out. It is not the proof: it has values and functions that no file has. Before you say "done", do the list at the end of `bloonk-verify`: `bloonk test` for each file with tests, `bloonk check` for the others, and one real run.
