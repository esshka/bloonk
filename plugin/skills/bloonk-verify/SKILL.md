---
name: bloonk-verify
description: "Use to find, catch and prevent mistakes in Bloonk code (`.bloonk` files), and before you say that Bloonk work is done: read an error of `bloonk check` or a failed `bloonk test`, handle failures with try/catch and `:fails`, write tests with fake files and clocks, add contracts, properties and models, or show that code is correct. Triggers: bloonk test, bloonk check, deftest, thrown?, `:pre`, `:post`, defproperty, defmodel, verify, blood trap, integer_overflow, requires_violation, rejected, refused, exit code 2, 'is this Bloonk code correct'."
---

# Find mistakes, and show that the code is right

First you find out in the live program (skill `bloonk-repl-driven-dev`), and then you keep what you found: as a test, a type, a contract, a property or a model.

Three things look like success and are not: a live program with a function that no file has, a test run that ran no tests, and a test that cannot fail. The steps here are against these three.

## Which check for which question

Take the first one that answers the question. The later ones cost more.

| Question | Check |
|---|---|
| Can wrong data come into this function? | a type: `[n :- i64]`, `:- User`. Blood refuses a wrong call before the program runs |
| Is only a part of the values allowed? | `(deftype Percent :- u64 (<= % 100))`. Blood refuses `(half 150)` before the program runs |
| Is each case there? | `defenum` with `match`. Blood refuses a missing case |
| Does it give the right answer for this value? | `deftest` |
| Must this be true at each call? | `{:pre [..] :post [..]}` on a function with types. The program **stops** when it is not true |
| Is it true for values that I did not think of? | `defproperty`: 200 random cases. It finds mistakes, and is not a proof |
| Can the steps come in a bad order: retry, lock, order, payment? | `defmodel`: it visits every state |

For one small function, a type and a `deftest` are enough. Do not write a model for a sum.

## Run the checks

| Command | Exit code |
|---|---|
| `bloonk check FILE` | 0: all good. 1: refused |
| `bloonk test FILE` | 0: all tests pass. 1: a test failed, or the code is refused. **2: no test ran** |
| `bloonk run FILE` | that of the program. 1: a failure that nobody caught. 101: the program stopped |

- `picked=3 passed=3 failed=0` is the good end. `executed=1 cached=2` is good too: two tests did not change, so Blood knows their result.
- Ignore `query-v2 ..`, `omitted=3 (use --all-reaching)` and `rerun: blood test ..`. They are words of Blood, and `bloonk` has no such options.
- `bloonk test main.bloonk` runs only the tests of `main.bloonk`. The files that it needs are checked, but their tests do **not** run.
- A file that nobody needs is not checked at all.
- So go through all files at the end. One command for each file, and look at each exit code. With a pipe such as `| tail`, you see the exit code of `tail`:

```sh
for f in $(find . -name '*.bloonk' -not -path './.blood/*'); do
  if grep -q '(deftest\|(defproperty\|(defmodel' "$f"; then bloonk test "$f"; else bloonk check "$f"; fi || echo "FAILED: $f"
done
```

## From a failed test to the reason

A failed `(is (= a b))` shows the line and both values. When the code under the test failed, you see where, and with which values:

```text
app.main.a-total (depth 0, Direct) native
  fail cases=1: blood failure: assert failed in app:app.main.a-total (main.bloonk:22:9)
660 != 600
app.main.a-price (depth 0, Direct) native
  fail cases=1: blood failure: assert failed in app:app.main.a-price (main.bloonk:25:1)
a number cannot be divided by zero
  (/ (:total item) (:count item)) is (/ 6 0)
  at price, main.bloonk:4
      item = {:total 6, :count 0}
  at main.bloonk:26
```

1. For two values: which one is wrong, the code or the test? Ask the live program for the inner parts of the left side, from the inside out, until one is wrong.
2. For a story: start at the top, and go down until you see who made the wrong value.
3. Correct the file. In a live program the tests run again by themselves, and `bloonk eval main.bloonk '(run-tests)'` shows the result.

## Messages

| Message | What to do |
|---|---|
| `this function must say what it uses: add {..}` | add exactly this text before the body, and then look at its callers |
| `this test uses X, and a test gets nothing from outside` | `(provide [SomeLayer] ..)` around the body of the test |
| `unbound_name: some_name` | a wrong name, no `:require`, or a function of Clojure that is not here: see the table in the skill `bloonk-language` |
| `type_mismatch: expected i64, found std.Option<i64>` | `(get xs 0 default)`, or `match` with `Option/None` |
| `type_mismatch: expected bool` | a typed test takes only `true` and `false`: `(not= n 0)`, `(some? x)` |
| `non_exhaustive_match` | add the case that it names. Do not add `_`, because then the next new case stays hidden |
| `contract_violation_static` | the value can never be right for the `deftype` |
| `unreachable_catch_arm` | alone: nothing in this `try` can fail like this, so remove the `catch`. Next to another message: correct the other one first |
| `no impl of std.Iter for std.Map` | write `(seq m)` in place of the map in the `for`, `doseq` or `map` |
| `linear_not_consumed` | close the value on each way out, or give it back |
| `argument_arity_mismatch` | the function has other parameters now: correct the callers that the message shows |
| `a function value cannot use the outside world` | call the function by its name, or do the outside work in a `doseq` |
| `Bloonk does not know the type here` | write it: `(let [x :- i64 ..] ..)` |
| `wanted a whole number, found nil` when it runs | plain data without this key came to a typed place. Look at the data, not at the type |
| `blood trap: integer_overflow`, `requires_violation`, `ensures_violation` | a stop, see below. `requires`: the **caller** is wrong. `ensures`: the **function** is wrong |

Correct the first message first. Bloonk's own messages (`[bloonk]`) come one at a time, so a new message after a correction is progress.
When the third correction of the same message fails, stop, and think about the types again: a small example in the live program is quicker than a fourth try.

## Failures and stops

| | A failure | A stop |
|---|---|---|
| Comes from | `throw`, wrong plain data, a file that is not there | a typed number that is too big, a broken `:pre` or `:post` |
| `catch` | works | **does not work**, and `finally` and `defer` do not run |
| Means | this can happen | there is a mistake in the program |

So check data from outside with `if` and `throw`, and not with `:pre`. For numbers from outside that can be very big, use plain data, or a limit before the calculation.

```clojure
(ns app.main)

(defstruct Full [seats :- i64] {:derive [Eq Show]})

(defn book [n :- i64] :- i64                    ; a failure with a type: each caller must catch it or name it
  {:fails [Full]}
  (if (> n 9) (throw (Full {:seats 9})) n))

(defn answer [n :- i64] :- str
  (try
    (str "seat " (book n))
    (catch Full {:keys [seats]} (str "only " seats " seats"))))

(defn check-age [age]                           ; plain data: a failure as in Clojure
  (if (< age 0) (throw (ex-info "negative" {:age age})) age))

(deftest the-last-seat
  (is (= (answer 9) "seat 9"))
  (is (= (answer 10) "only 9 seats"))
  (is (thrown? Full (book 10))))

(deftest bad-ages
  (is (thrown? Exception (check-age -1)))
  (is (thrown? Exception (check-age "old")))
  (is (= (try (check-age -1) (catch Exception e (ex-data e))) {:age -1})))
```

- Catch the failure that you can answer. `(catch Exception _ nil)` hides mistakes too.
- The same test for many values: `(are [x y] (= (half x) y) 4 2, 6 3)`, with `(:require [clojure.test :refer [are]])`.
- Test each failure that you throw, and the values at each limit: 0, 1, the last good one, the first bad one, empty, `nil`.

## Tests with no real world

A test gets no files, no clock and no output, so it gives the same answer each time. Give it a layer:

```clojure
(ns app.main)

(defn save-line [path :- str line :- str] :- unit
  {:needs [std.sys.Fs] :fails [std.sys.IoError]}
  (std.sys.Fs/write_atomic path (str line "\n")))

(defn greet [who]
  {:needs [std.sys.Stdio] :fails [std.sys.IoError]}
  (println "hi" who))

(deftest a-file
  (provide [std.sys.MemFs]
    (save-line "/a.txt" "one")
    (is (= (std.sys.Fs/read_text "/a.txt") "one\n"))
    (is (thrown? std.sys.IoError (std.sys.Fs/read_text "/b.txt")))))

(deftest the-output
  (provide [std.sys.Stdio.Capture]
    (greet "Ann")
    (is (= (std.sys.Stdio.Capture/stdout_text) "hi Ann\n"))))
```

Others: `std.sys.Clock.Fixed`, `std.sys.Env.Test`, `std.sys.Random.Fixed`, and a layer of your own for your own service.

## Contracts, properties and models

`defproperty` and `defmodel` need one command first, in the folder of `package.blood`: `blood pkg add verify`. It changes `package.blood`.

```clojure
(ns app.main)

(defn clamp [n :- i64 low :- i64 high :- i64] :- i64
  {:pre [(<= low high)] :post [(<= low %) (<= % high)]}
  (max low (min n high)))

(defproperty clamp-twice [n :- i64 :in [-20 20]]
  (= (clamp (clamp n 0 9) 0 9) (clamp n 0 9)))

(defstruct Stock [left :- i64] {:derive [Copy Eq Hash Show]})
(defenum Event Buy Return {:derive [Copy Show]})

(defn after-buy [s :- Stock] :- Stock
  (assoc s :left (dec (:left s))))

(defmodel shop [checks-stock]                   ; a switch for each safety rule
  (start (Stock {:left 2}))
  (actions Event/Buy Event/Return)
  (step [s :- Stock e :- Event]
    (match e
      Event/Buy (if (and checks-stock (= (:left s) 0)) Option/None (Option/Some (after-buy s)))
      Event/Return (if (>= (:left s) 2) Option/None (Option/Some (assoc s :left (inc (:left s)))))))
  (never "more sold than there is" [s] (< (:left s) 0)))
```

- Good properties: there and back gives the same, two times is the same as one time, the slow simple way gives the same as the fast one, nothing gets lost.
- `clamp-twice is false for: n=..` shows the bad values. Make a `deftest` from them, and then correct the code.
- A model also runs with each switch off. This broken twin **must** break a rule. `all rules hold also when .. is false` means that the model does not test your rule, so correct the model.
- `Proved` is about the model. It says something about the program only when both use the same functions, as `after-buy` here.
- When you report it, use the word of the tool: "Proved for all N states of the model", "no counterexample in 200 random cases", "tests pass". Do not say "proved" for a test or a property.

## Can the test fail?

A test that was never red shows nothing. For the main rule of your change, break the code on purpose, for example `<` in place of `<=`. Run the test, see it fail, and put the code back. When it stays green, the test is too weak.

## Done means

- [ ] all code is in files, and nothing lives only in the live program
- [ ] each `.bloonk` file has exit code 0, with `test` or `check`, in a run **after** the last change
- [ ] the number `picked=` is the number of tests that you expect
- [ ] each new failure has a test, and the main test was red once
- [ ] the program itself ran once with real input: `bloonk run`
- [ ] the `bloonk dev` that you started is stopped
- [ ] your report says what ran, what it showed, and what you did not check
