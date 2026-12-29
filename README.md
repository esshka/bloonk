# Bloonk

Clojure syntax that compiles to [Blood](https://blood-lang.org) source.
Blood then checks the types, ownership, effects and contracts. This is an early version (step 4).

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
./bloonk run examples/shapes.bloonk
./bloonk test examples/collections.bloonk
./bloonk test examples/airlock.bloonk      # a proof
```

`bloonk check|test|run|build FILE.bloonk` writes `FILE.blood` next to your file, then runs `blood` on it.
It never overwrites a Blood file that it did not make. Errors show the line of the `.bloonk` file.

Your folder needs a `package.blood`. One line is enough: `Package { name: "app" }`.

## What works now

- `ns`, `defn` (types are needed: `n :- i64`), `deftest`, `is`, `println`
- `let`, `if`, `do`, `loop`, `recur`, `when`, `cond`, `->`, `->>`
- `+ - * / quot rem mod inc dec`, `= not= < > <= >=`, `and or not`, `str`
- `:pre`, `:post`, `:needs`, `:fails`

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
- `{:linear true}` is for a thing that must be closed exactly once. A function that closes it says `[(move t) :- Ticket]`.
- Type parameters: `{:types [T]}`, or `{:types [(T std.Ord)]}` with a rule for the type.
- Vectors and maps: `[1 2]`, `{"a" 1}`, `conj`, `assoc`, `get`, `count`, `map`, `filter`, `reduce`, `(fn [x] ..)`, `#(* 2 %)`.
- `conj` and `assoc` change the value in place at its last use, and a copy before that. So your values never change.

## Proofs

First add Blood's `verify` package to your own package: `blood pkg add verify --test`.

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
- `Proved` is about the **model**, not about other code. Use the same functions in the model and in your program.
- A property is not a proof. Bloonk says so in its output.
- A model with more than 100,000 states is not proved. Make it smaller, or set `{:max-states 1000000}`.
- If a property stops the program (for example a number that is too big), Blood cannot show the values.

The full example is `examples/airlock.bloonk`.

## Use Blood code

Bloonk reads the signature of each Blood function that you call, and makes the call fit.

- Full path: `(std.text.trim s)`. Short name: `(:require [std.text :as t])` in `ns`, then `(t/trim s)`.
- Method: `(.trim s)`. Field: `(.-name user)`. Bloonk must know the type of the value.
- `move`, `.clone()` and `?` come by themselves. A value moves at its last use, and is copied before that.
- Only a change is visible: `(.push (mut xs) 1)`. It works on a local from `let`, or on a parameter written as `(mut xs)`.
- `main` gets its `:needs` and `:fails` from its calls. Other functions must say them. If you forget, the error shows the exact text to add.
- `.bloonk` and `.blood` files in one package can call each other.

## Different from Clojure

- `/` is only for floats, `quot` only for whole numbers. Blood refuses the other use.
- `mod` is only for `i64`.
- `=` and the other comparisons take exactly 2 values.
- `and`, `or` and tests in `if` take only `true` and `false`.
- Very big and very small floats print as `1e21`, not `1.0E21`.
- A whole number that is too big stops the program.
- `map` and `filter` work at once, only on vectors, and give a vector. There are no lazy sequences.
- `fn` and `#( )` work only as the first value of `map`, `filter` and `reduce`.
- `(get xs 0)` gives an `Option`. `(get xs 0 default)` gives the value.
- `assoc` on a vector fails with `std.NotFound` if the place is not there.
- `(println [1 2])` prints `[1, 2]`.
- A `loop` binding cannot use an earlier binding of the same `loop`.
- `a-b` and `a_b` cannot be used together: they have the same name in Blood.

## Limits

- Bloonk does not know the fields of a struct that is written in Blood. Bind the field first: `(let [n :- str (:name user)] ..)`.
- An empty `[]` or `{}` needs a type from its place, such as `(let [xs :- (Vec i64) []] ..)`.
- Keywords work only as field names. Maps with keyword keys come later.
- A test cannot call a function that needs the outside world, such as `println`.
- `bloonk` compiles one file for each command. If you change two `.bloonk` files, run `bloonk check` on both.
- A stop at run time in `bloonk run` shows the line of the `.blood` file.

## Test

`test/all.sh` runs every check. The tests with no Blood calls run on real Clojure too, so it needs `clojure`.
