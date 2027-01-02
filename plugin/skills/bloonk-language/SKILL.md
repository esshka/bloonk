---
name: bloonk-language
description: "The forms of Bloonk, and what is not like Clojure: use it when you write, change, review or port `.bloonk` code, also when you know Clojure well. It has the habits from Clojure that fail with what to write in their place, types, `{:needs [..]}` and `{:fails [..]}`, services and layers, calls to Blood code, and the way through the guide. Triggers: unbound_name for a Clojure function, `:- i64`, defstruct, defservice, deflayer, provide, atom, swap!, slurp, re-find, port Clojure to Blood."
---

# The Bloonk language

Bloonk looks like Clojure, but it is another language: no JVM, no Java classes, no `def` in a file.
**Do not write it from memory of Clojure.** Is a function there, and what does it give? Ask the live program (skill `bloonk-repl-driven-dev`), it takes less than a second:

```sh
bloonk eval main.bloonk '(partition-by odd? [1 3 4])'      # [[1 3] [4]]
bloonk eval main.bloonk '(reductions + [1 2])'             # unbound_name
```

So Bloonk has `partition-by`, and it has no `reductions`.

**Not sure what a name does here, or how it is called?** Ask for its text. This needs no compiler, so it takes 0.02 seconds:

```sh
bloonk eval main.bloonk '(doc reduce)'                     # ([f start xs])
bloonk eval main.bloonk '(apropos "sort")'                 # (clojure.core/sort clojure.core/sort-by)
bloonk eval main.bloonk '(dir clojure.set)'                # union
bloonk eval main.bloonk '(doc clojure.walk/postwalk)'      # ([f form])
bloonk eval main.bloonk '(doc std.sys.Fs/read_text)'       # fn read_text(path: str) -> str
```

`(doc name)` has the parameters, one or two sentences and an example. An example with `=>` is true in Bloonk. `(apropos "part")` gives all names with this text, and `(find-doc "text")` looks into the descriptions too. A function or a macro of Clojure or of its libraries that `apropos` does not find is not in Bloonk.

All forms are in the guide: https://raw.githubusercontent.com/esshka/bloonk/main/GUIDE.md. Where somebody built `bloonk` from its repository, `GUIDE.md` is next to the program. It is long: list its parts with `grep -n '^##'`, and read the one that you need.

When this skill and the compiler do not agree, the compiler is right: Bloonk changes fast.

## A project

```text
my-app/
  package.blood      Package { name: "app" }
  main.bloonk        (ns app.main (:require [app.lib.prices :as p]))
  lib/prices.bloonk  (ns app.lib.prices)
```

| Command | What it does |
|---|---|
| `bloonk check FILE.bloonk` | checks the file and all files that it needs, and runs nothing |
| `bloonk test FILE.bloonk` | checks the same, and runs the tests of **this file only** |
| `bloonk run FILE.bloonk [-- ARGS]` | runs `main` |
| `bloonk build FILE.bloonk -o OUT` | makes a program |
| `bloonk dev FILE.bloonk` | keeps the program alive, and takes each change of the files. With `--page` before the file, a web page shows it to people |
| `bloonk eval FILE.bloonk 'CODE'` | asks the live program |

`bloonk` writes `FILE.blood` next to each file, `bloonk_data.blood`, and the folder `.blood/`. Never change these by hand: change the `.bloonk` file. A `.blood` file without that note at its top is code of a person.

## How a file looks

```clojure
(ns app.main
  (:require [clojure.string :as str]))

(defn tax-percent [] 20)                       ; a constant is a function with no parameters

(defstruct Item [name :- str, cents :- i64] {:derive [Eq Show Data]})

(defn total [items :- (Vec Item)] :- i64       ; with types: Blood checks each call before the program runs
  (reduce + 0 (map :cents items)))

(defn with-tax [cents :- i64] :- i64
  {:pre [(>= cents 0)] :post [(>= % cents)]}
  (+ cents (quot (* cents (tax-percent)) 100)))

(defn names [items]                            ; with no types: plain data, as in Clojure
  (str/join ", " (sort (map :name items))))

(deftest a-total
  (let [items [(Item {:name "tea" :cents 300}) (Item {:name "bread" :cents 200})]]
    (is (= (with-tax (total items)) 600))
    (is (= (names items) "bread, tea"))))

(defn main []
  (println (with-tax 500)))
```

**Which types?** Plain data is right for a first version, and for code that only moves maps around. Write types where data comes in, and where a wrong number costs something. `{:derive [Data]}` lets a struct become a map and back, with a check. A map from outside becomes a `User` when it enters a place with `:- User`.

## Habits from Clojure that fail

Bloonk refuses these. Write the other form at once:

| Instead of | Write |
|---|---|
| `(def limit 10)` in a file | `(defn limit [] 10)`. `def` works only in the REPL |
| `defn-`, `defonce`, `declare` | `defn`. The order of functions in a file is not important |
| `(prn x)`, `(printf "%d" n)` | `(println (pr-str x))`, `(println (format "%d" n))` |
| a global `(def stock (atom {}))`, `(atom 0)` in a function | give the value to a function, and get the new value back: `loop`, `reduce`. If state must live longer: an atom in the `:let` of a layer, and for tasks a `ref` |
| `(run! println xs)`, `(map println xs)` | `(doseq [x xs] (println x))` |
| `with-redefs`, `binding` | a service, and another layer in the test |
| `volatile!` in a transducer of your own | the steps that are there: `(distinct)`, `(take n)`, `(partition-all n)`, `(map-indexed f)`, in a `comp` |
| `(let [xf (map f)] (chan 10 xf))`, `(chan 10 xf on-failure)` | `(chan 10 (map f))`, or a function that gives the steps: `(chan 10 (steps))`. For failures, a `try` in `f` |
| `(first "abc")`, `(seq "abc")` | `subs`, or `(str/split "abc" #"")` |
| `re-find`, `re-seq`, `re-matches`, groups `( )` | `str/split`, `str/includes?`, `str/index-of`. To check a text: `(and (not= s "") (= "" (str/replace s #"^[a-z]+$" "")))`. For numbers: `parse-long` |
| `(Long/parseLong s)` | `(parse-long s)`. It gives `nil` for a wrong text, and does not fail |
| `clojure.zip`, `clojure.data.json`, `clojure.java.io` | `clojure.walk/postwalk` for a tree, `std.json` and `std.sys.Fs` of Blood. These libraries are there: `clojure.string`, `clojure.set`, `clojure.walk`, `clojure.data`, `clojure.math`, `clojure.edn`, `clojure.pprint`, `clojure.core.async` |
| `[clojure.test :as t]`, `(:use clojure.test)` | `[clojure.test :refer [deftest is testing are]]` |
| `(run! pprint xs)`, `(map pprint xs)` | `(doseq [x xs] (pprint x))` |
| `slurp`, `spit` | `(std.sys.Fs/read_text path)`, `(std.sys.Fs/write_atomic path text)` |
| `(rand-int n)`, `(System/currentTimeMillis)`, `(.toUpperCase s)` | functions of Blood, such as `(std.sys.Random/bytes 2)` and `(std.sys.Clock/now)`, or `clojure.string`. There is no Java |
| `proxy`, `(reify Object (toString [_] ..))` | a protocol of your own, with `reify` or `defrecord`, or a layer |
| `(/ 7 2)` | `(quot 7 2)`, or `(/ 7.0 2)`. There are no ratios |

A method can be in another file than its `defmulti` or its protocol, as in Clojure: `(defmethod s/area :square [x] ..)`, `(extend-type s/Circle n/Named ..)`. Only the files that the file of your command needs count, so `bloonk test shapes.bloonk` does not know the methods in a file that `shapes.bloonk` does not need. When all of them must be there, run the command on the file that needs them.

`(derive ::circle ::shape)`, `underive` and `prefer-method` stand **only at the top level**: they are facts for the whole program. In a function, use a hierarchy as a value, and give it back: `(derive h :circle :shape)` with `(make-hierarchy)` for the first `h`. `isa?`, `parents`, `ancestors` and `descendants` work with the facts, or with an `h` before the tags. `defmulti` takes `:default ::other` and `:hierarchy (atom (kinds))`, where `kinds` is a function of the same file with no parameters. A tag is a keyword or a symbol, never a class. There is no `remove-method`, `methods` or `get-method`.

A protocol is for plain data and records. **For a `defstruct`, a `defenum`, `i64` or `str`, use a trait**, and Blood refuses a call for a type without the code:

```clojure
(deftrait Priced
  (price "Doc first." [self] :- i64)           ; `self` has no type: it is the type itself
  (twice [self] :- i64 (* 2 (price self))))    ; default code

(extend-type Item
  Priced (price [x] (:cents x))                ; only names, the trait has the types
  Show (show [x out] (.push (mut out) (:name x))))      ; a trait of Blood

(defn total [xs :- (Vec T)] :- i64 {:types [(T Priced)]} (reduce + 0 (map price xs)))
```

A function of a trait has one list of parameters, and no `:needs`: for the outside world, use a service. To fail, the trait must say `{:fails [bloonk.data.Bad]}`. Call it with a value whose type is known, not with a plain map. `{:derive [Eq Show Ord]}` is shorter when the usual code is right. There are no traits on the web page or in a `sandbox`.

`(reify Shape (area [_] ..))` works, and its code sees the locals around it. They go in as copies, so they must be plain data: read an atom before it. A method can print and use files with `{:needs [..]}`, but a function value cannot. So give a `reify` to a function that must call such code.

These run, but they do something else than in Clojure, so they are worse:

- `map`, `filter` and `for` on a vector work **at once** and give a **vector**, so `conj` puts a new item at the end. They are lazy only on a lazy sequence, such as `(range)`. In a `for`, one lazy list in any place is enough. Code that prints or uses a service always works at once.
- A lazy sequence does not keep its items: a second walk calculates them again. Keep slow work with `(vec (take n xs))`.
- In a place with a type, `if`, `and` and `or` take only `true` and `false`. On plain data, only `nil` and `false` are false.
- `(get xs 0)` on a typed vector or map gives an `Option`. `(get xs 0 default)` gives the value.
- A **typed** whole number that gets too big, or that is divided by zero outside of a `try`, **stops the program**, and nothing can catch it. In plain data it is a failure that you can catch.
- A set and a map keep the order in which their items came. Clojure has another order, so `sort` before you compare the output of a port.
- `a-b` and `a_b` are the same name for Blood, so use only one of them.
- A function that you store or pass, such as `(partial f 1)`, cannot print or use files. Call such a function by its name, in a `doseq` or a `map`.
- The steps of a transducer can print and use files when they stand **in the call**: `(into [] (comp (map read-one) (take 3)) files)`. Then they are one fast loop too. A transducer from a function or a `let` cannot.
- `(into [] (halt-when bad?) xs)` gives the first bad item as the whole result, as in Clojure. In `sequence`, `eduction`, a channel and `pipeline`, a `halt-when` only ends the items, and its second function gets `nil` for the result so far.
- A failure in the steps of `(chan 10 (map f))` goes to the `>!` with the bad value, and breaks the channel. Clojure prints it and goes on. Catch it in `f` to skip a bad value: `(keep (fn [s] (try (read-one s) (catch Exception _ nil))))`.

## A program for the terminal

```clojure
(ns app.main
  (:require [clojure.string :as str]))

(defn report [text]                             ; the work: plain data in, plain data out
  (str (count (str/split-lines text)) " lines"))

(defn read-file [path :- str] :- str
  {:needs [std.sys.Fs]}
  (try
    (std.sys.Fs/read_text path)
    (catch Exception _ (throw (ex-info (str "cannot read " path) {})))))

(deftest reports
  (is (= (report "a\nb") "2 lines"))
  (provide [std.sys.MemFs]
    (std.sys.Fs/write_atomic "/a.txt" "one")
    (is (= (report (read-file "/a.txt")) "1 lines"))
    (is (thrown? Exception (read-file "/b.txt")))))

(defn main [& args]                             ; bloonk run main.bloonk -- a.txt
  (if-let [path (first args)]
    (println (report (read-file path)))
    (throw (ex-info "usage: main FILE" {}))))
```

- A failure that leaves `main` shows `bloonk: cannot read b.txt` on the error output, and the exit code is 1. Without the `catch`, it shows only the name of the failure, and not the file.
- Keep `main` small, and test the functions that it calls. `main` itself does not run in a test.

## The outside world is in the signature

A function that prints, reads files or uses a clock says so. Plain calculations stay without it.

```clojure
(ns app.main)

(defservice Prices                              ; what the program asks from outside
  (price-of [name :- str] :- i64))

(deflayer Fixed [cents :- i64] :- Prices        ; one answer to it, here for tests
  (price-of [name] cents))

(defn cost [name :- str n :- i64] :- i64
  {:needs [Prices]}
  (* n (Prices/price-of name)))

(defn report [name :- str]
  {:needs [Prices std.sys.Stdio] :fails [std.sys.IoError]}
  (println name (cost name 2)))

(deftest a-cost
  (provide [(Fixed 150)]
    (is (= (cost "tea" 2) 300))))

(defn main []
  (provide [(Fixed 100)]
    (report "tea")))
```

- Do not guess the row. Write the function without it, and run `bloonk check`. The error has the exact text to add: ``add `{:needs [std.sys.Stdio] :fails [std.sys.IoError]}` before its body``.
- `main` gets files, the clock, threads and the output by itself. A test gets nothing by itself.
- Each caller needs the row too. When the row grows through many functions, the print or the read is too deep: give the value back, and print it in `main`.

## Blood code

- Full path: `(std.text.trim s)`. Short name: `(:require [std.text :as t])`. Method: `(.trim s)`.
- Find a function with `blood map --sig 'std.text.*'`, and read its signature with `blood show --sig std.text.trim`. `blood` is in `~/.blood/bin`.
- Do not write `move`, `.clone()` or `?`. Bloonk adds them.

## Which part of the guide

| You need | Part of `GUIDE.md` |
|---|---|
| patterns, `& more`, `:or` | Parameters and patterns |
| `defstruct`, `defenum`, `match`, `deftype` | Data and types |
| records, protocols and `reify`, or `defmulti` and `derive` | Protocols and records, Methods |
| `deftrait`, `extend-type` for a `defstruct`, your own `Show` or `Ord` | Traits |
| a method in another file than its `defmulti` or its protocol | More than one file |
| `clojure.set`, `clojure.walk`, `pprint` and the other libraries | Other libraries of Clojure |
| which functions of Clojure are there | Functions and macros of Clojure |
| `(into [] (map f) xs)`, `transduce`, `reduced` | Transducers |
| `defmacro` | Macros |
| `pmap`, `race`, `go`, `ref`, `dosync` | Tasks, Channels, Transactions |
| code from an agent or a user, run safely. One `:steps` is for all code, also in a `sandbox` in a clause | A sandbox for code that you do not trust |
| Bloonk in a `.blood` file, with no `bloonk` command | Bloonk inside a Blood file |
| a web page | WebAssembly |
