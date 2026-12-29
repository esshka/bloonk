# Bloonk

Clojure syntax that compiles to [Blood](https://blood-lang.org) source.
Blood then checks the types, ownership, effects and contracts. This is the first version (step 1).

## Start

You need Blood 0.0.24. Its installer puts it in `~/.blood/bin`.

```sh
~/.blood/bin/blood build bloonk.main -o bloonk
./bloonk run examples/sum.bloonk     # prints 55
./bloonk test examples/numbers.bloonk
```

`bloonk check|test|run|build FILE.bloonk` writes `FILE.blood` next to your file, then runs `blood` on it.
It never overwrites a Blood file that it did not make. Errors show the line of the `.bloonk` file.

Your folder needs a `package.blood`. One line is enough: `Package { name: "app" }`.

## What works now

- `ns`, `defn` (types are needed: `n :- i64`), `deftest`, `is`
- `let`, `if`, `do`, `loop`, `recur`, `when`, `cond`, `->`
- `+ - * / quot rem mod inc dec`, `= not= < > <= >=`, `and or not`, `str`
- `:pre`, `:post`, `:needs`, `:fails`, and `(? call)` to pass a failure up
- each Blood function by its full path: `(std.text.trim s)`
- `.bloonk` and `.blood` files in one package can call each other

## Different from Clojure

- `/` is only for floats, `quot` only for whole numbers. Blood refuses the other use.
- `mod` is only for `i64`.
- `=` and the other comparisons take exactly 2 values.
- `and`, `or` and tests in `if` take only `true` and `false`.
- Very big and very small floats print as `1e21`, not `1.0E21`.
- A whole number that is too big stops the program.
- A `loop` binding cannot use an earlier binding of the same `loop`.
- `a-b` and `a_b` cannot be used together: they have the same name in Blood.

## Limits of step 1

- You cannot return a `str` parameter as it is: write `(str s)`. Step 2 fixes this.
- `bloonk` compiles one file for each command. If you change two `.bloonk` files, run `bloonk check` on both.
- A stop at run time in `bloonk run` shows the line of the `.blood` file.

## Test

`test/all.sh` runs every check. The tests in `examples/` run on Blood and also on real Clojure, so it needs `clojure`.
