# Bloonk

Clojure syntax that compiles to [Blood](https://blood-lang.org) source.
Blood then checks the types, ownership, effects and contracts. This is an early version (step 2).

```clojure
(ns demo.hello)

(defn main [] :- unit
  (println "Hello, world!"))
```

## Start

You need Blood 0.0.24. Its installer puts it in `~/.blood/bin`.

```sh
~/.blood/bin/blood build bloonk.main -o bloonk
./bloonk run examples/hello.bloonk
./bloonk run examples/lines.bloonk -- README.md
./bloonk test examples/numbers.bloonk
```

`bloonk check|test|run|build FILE.bloonk` writes `FILE.blood` next to your file, then runs `blood` on it.
It never overwrites a Blood file that it did not make. Errors show the line of the `.bloonk` file.

Your folder needs a `package.blood`. One line is enough: `Package { name: "app" }`.

## What works now

- `ns`, `defn` (types are needed: `n :- i64`), `deftest`, `is`, `println`
- `let`, `if`, `do`, `loop`, `recur`, `when`, `cond`, `->`
- `+ - * / quot rem mod inc dec`, `= not= < > <= >=`, `and or not`, `str`
- `:pre`, `:post`, `:needs`, `:fails`

## Use Blood code

Bloonk reads the signature of each Blood function that you call, and makes the call fit.

- Full path: `(std.text.trim s)`. Short name: `(:require [std.text :as t])` in `ns`, then `(t/trim s)`.
- Method: `(.trim s)`. Field: `(.-name user)`. Bloonk must know the type of the value.
- `move`, `.clone()` and `?` come by themselves. A value moves at its last use, and is copied before that.
- Only a change is visible: `(.push (mut xs) 1)`. It works on a local from `let`, not on a parameter.
- `main` gets its `:needs` and `:fails` from its calls. Other functions must say them. If you forget, the error shows the exact text to add.
- `.bloonk` and `.blood` files in one package can call each other.

## Different from Clojure

- `/` is only for floats, `quot` only for whole numbers. Blood refuses the other use.
- `mod` is only for `i64`.
- `=` and the other comparisons take exactly 2 values.
- `and`, `or` and tests in `if` take only `true` and `false`.
- Very big and very small floats print as `1e21`, not `1.0E21`.
- A whole number that is too big stops the program.
- A `loop` binding cannot use an earlier binding of the same `loop`.
- `a-b` and `a_b` cannot be used together: they have the same name in Blood.

## Limits

- Bloonk does not know the type of a field, or of a part of a generic type. Bind it first: `(let [n :- str (.-name user)] ..)`.
- A test cannot call a function that needs the outside world, such as `println`.
- `bloonk` compiles one file for each command. If you change two `.bloonk` files, run `bloonk check` on both.
- A stop at run time in `bloonk run` shows the line of the `.blood` file.

## Test

`test/all.sh` runs every check. The tests with no Blood calls run on real Clojure too, so it needs `clojure`.
