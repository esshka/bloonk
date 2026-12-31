#!/bin/sh
# Runs every check. Checks that do not depend on each other run at the same time, 8 at most.
# `SEEDS="11 12 13 14" test/all.sh` tries other random programs.
set -eu
cd "$(dirname "$0")/.."
PATH="$HOME/.blood/bin:$PATH"
logs=$(mktemp -d)
trap 'rm -rf "$logs"' EXIT

# job NAME COMMAND...: runs in the background and keeps its output and its result.
job() {
    name=$1
    shift
    while [ "$(pgrep -P $$ | wc -l)" -ge 8 ]; do sleep 0.2; done
    { if "$@" >"$logs/$name" 2>&1; then :; else echo "$name" >>"$logs/failed"; fi; } &
}

# Waits for all jobs, and stops with their output if one failed.
finish() {
    wait
    if [ -e "$logs/failed" ]; then
        while read -r name; do echo "== FAILED: $name"; cat "$logs/$name"; done <"$logs/failed"
        exit 1
    fi
}

# own_folder FILE: makes a package with only this file, and prints its folder.
# Only a file with proofs gets the `verify` package, because Blood needs time to compile it.
own_folder() {
    folder=$(mktemp -d "$logs/XXXXXX")
    cp "$1" "$folder/"
    if grep -q '(defmodel\|(defproperty' "$1"; then
        cp examples/package.blood examples/package.lock "$folder/"
    else
        echo 'Package { name: "examples" }' >"$folder/package.blood"
    fi
    echo "$folder"
}

# example NAME [WANT [ARGS...]]: its tests pass, and `run` prints WANT.
example() {
    folder=$(own_folder "examples/$1.bloonk")
    if grep -q '(deftest' "examples/$1.bloonk"; then ./bloonk test "$folder/$1.bloonk" || return 1; fi
    [ $# -gt 1 ] || return 0
    file="$folder/$1.bloonk"
    want=$2
    shift 2
    got=$(./bloonk run "$file" "$@")
    [ "$got" = "$want" ] || { echo "want: $want"; echo "got: $got"; return 1; }
}

# refused FILE: Blood refuses the file, at the place and with the words of its first line.
refused() {
    folder=$(own_folder "$1")
    want=$(sed -n '1s/^; wants: //p' "$1")
    if got=$(./bloonk check "$folder/$(basename "$1")" 2>&1); then echo "this file was accepted"; return 1; fi
    place=${want%%: *}
    words=${want#*: }
    case $got in *"$words"*"$place"*) ;; *) echo "want: $want"; echo "got: $got"; return 1 ;; esac
}

# A session with a file: changed functions, a crash, mistakes, and `:reload`.
repl_session() {
    folder=$(mktemp -d "$logs/XXXXXX")
    cp -R test/repl/. "$folder/"
    bloonk="$PWD/bloonk"
    # The places in memory are new each time.
    (cd "$folder" && "$bloonk" repl main.bloonk <session.txt 2>&1 | grep -v '^  #[0-9]') | diff test/repl/answers.txt -
}

random_session() { clojure -M test/repl.clj ./bloonk "$1" 25; }

proved() {
    folder=$(own_folder examples/airlock.bloonk)
    got=$(./bloonk test "$folder/airlock.bloonk") || { echo "$got"; return 1; }
    case $got in *'airlock: Proved for all 3 states'*'1 broken twin(s) Violated'*) ;; *) echo "$got"; return 1 ;; esac
}

# With a wrong safety rule, Bloonk shows how both doors open.
wrong_model() {
    folder=$(own_folder examples/airlock.bloonk)
    sed 's/(and interlock (= (:inner s) Door\/Open))/(and interlock (= (:inner s) Door\/Shut))/' examples/airlock.bloonk >"$folder/airlock.bloonk"
    if got=$(./bloonk test "$folder/airlock.bloonk" 2>&1); then echo "the wrong model passed"; return 1; fi
    case $got in *'airlock is Violated: both doors are open'*'Action.Outer: State { inner: Door.Open, outer: Door.Open }'*) ;; *) echo "$got"; return 1 ;; esac
}

# The text in the compiler is the runtime that the unit tests check.
embedded() { runtime/embed.sh "$logs/text" && diff -r "$logs/text" runtime/text; }

# core_file NAME: the Blood file in the compiler is what the compiler makes from the Bloonk file.
core_file() {
    folder=$(own_folder "core/$1.bloonk")
    ./bloonk macros "$folder/$1.bloonk" && diff "$folder/$1.blood" "core/$1.blood"
}

# A changed macro runs in its new form, and not from the program that was built before.
changed_macro() {
    folder=$(own_folder examples/macros.bloonk)
    [ "$(./bloonk run "$folder/macros.bloonk")" = 'a macro made this' ] || return 1
    sed 's/nil (do ~@body)/nil "changed"/' examples/macros.bloonk >"$folder/macros.bloonk"
    [ "$(./bloonk run "$folder/macros.bloonk")" = 'changed' ]
}

# One command works on a file and all files that it needs.
two_files() {
    folder=$(mktemp -d "$logs/XXXXXX")
    cp -R test/two_files/. "$folder/"
    ./bloonk test "$folder/main.bloonk" && [ "$(./bloonk run "$folder/main.bloonk" -- Ann Bo)" = 'Ann!
Bo!' ] || return 1
    # A mistake in the other file shows the line there.
    sed 's/(\* 2 n)/(when)/' test/two_files/lib/my-macros.bloonk >"$folder/lib/my-macros.bloonk"
    if got=$(./bloonk check "$folder/main.bloonk" 2>&1); then echo "this was accepted"; return 1; fi
    case $got in *'my-macros.bloonk:10:17'*) ;; *) echo "$got"; return 1 ;; esac
}

# A Blood file can name plain data before any `.bloonk` file needed it, also in the first command on a package.
blood_files() {
    for command in run test repl; do
        folder=$(mktemp -d "$logs/XXXXXX")
        cp -R test/blood_files/. "$folder/"
        case $command in
            run) [ "$(./bloonk run "$folder/cart.bloonk")" = 'total: 360' ] || return 1 ;;
            test) ./bloonk test "$folder/cart.bloonk" || return 1 ;;
            repl) [ "$(echo '(report [10])' | ./bloonk repl "$folder/cart.bloonk")" = '"total: 12"' ] || return 1 ;;
        esac
    done
}

# Four commands at the same time on one package, and one more that dies on the way: each of them does its own job right.
at_once() {
    folder=$(mktemp -d "$logs/XXXXXX")
    echo 'Package { name: "m" }' >"$folder/package.blood"
    echo '(ns m.a (:require [m.b :as b])) (defmacro twice [x] `(+ ~x ~x)) (defn f [n] (if (= n 0) 5 (b/g n))) (defn main [] (println "a" (f 3) (twice 4)))' >"$folder/a.bloonk"
    echo '(ns m.b (:require [m.a :as a])) (defn g [n] (a/f (- n 1))) (defn main [] (println "b" (g 2)))' >"$folder/b.bloonk"
    ./bloonk run "$folder/a.bloonk" >/dev/null 2>&1 &
    victim=$!
    for i in 1 2; do
        ./bloonk run "$folder/a.bloonk" >"$folder/a$i" 2>/dev/null &
        ./bloonk run "$folder/b.bloonk" >"$folder/b$i" 2>/dev/null &
    done
    sleep 0.4
    kill -9 $victim 2>/dev/null || true
    wait
    [ "$(cat "$folder/a1" "$folder/a2" "$folder/b1" "$folder/b2")" = 'a 5 8
a 5 8
b 5
b 5' ]
}

# core_model FILE NAME TWINS: a model of Bloonk itself is proved for all of its states, and each broken twin fails.
core_model() {
    folder=$(mktemp -d "$logs/XXXXXX")
    cp verify/* "$folder/"
    got=$(./bloonk test "$folder/$1.bloonk") || { echo "$got"; return 1; }
    case $got in *"$2: Proved for all "*"$3 broken twin(s) Violated"*) ;; *) echo "$got"; return 1 ;; esac
}

# An editor gets the same answers as from the real nREPL server of Clojure.
editor() { clojure -J-Djdk.attach.allowAttachSelf -Sdeps '{:deps {nrepl/nrepl {:mvn/version "1.3.1"}}}' -M test/nrepl.clj ./bloonk; }

# Bloonk code in the text of Blood functions, with the package that `package.sh` makes.
inside_folder() {
    folder=$(mktemp -d "$logs/XXXXXX")
    mkdir "$folder/app"
    ./package.sh "$folder/bloonk"
    echo 'Workspace { members: ["app", "bloonk"] }' >"$folder/workspace.blood"
    cp "test/$1"/* "$folder/app/"
}
inside() {
    inside_folder inside
    cd "$folder"
    blood test app && blood check && [ "$(blood run inside.shop.main)" = '2 4
3 9
end 4
end -4
-1' ]
}

# Each `wants:` line of the file is in what Blood says about it.
inside_refused() {
    inside_folder inside_refused
    cd "$folder"
    if blood check app --all-errors >said 2>&1; then echo "this file was accepted"; return 1; fi
    sed -n 's/^\/\/ wants: //p' app/refused.blood >wants
    while read -r line; do grep -qF "$line" said || { echo "want: $line"; cat said; return 1; }; done <wants
    [ "$(grep -c '^\[' said)" = "$(grep -c '^pub fn' app/refused.blood)" ]
}
random_inside() { clojure -M test/random.clj inside "$1" 60; }

# A project can have `.bloonk` files next to such Blood files. Then both use the code of the package, here from Git.
inside_and_files() {
    folder=$(mktemp -d "$logs/XXXXXX")
    bloonk="$PWD/bloonk"
    ./package.sh "$folder/git"
    (cd "$folder/git" && git init -q . && git add . && git -c user.name=test -c user.email=test@localhost commit -qm test && git tag v1)
    mkdir "$folder/app"
    cp test/inside/shop.blood "$folder/app/"
    cd "$folder/app"
    echo "Package { name: \"inside\", deps: [Dep { name: \"bloonk\", source: .Git { url: \"file://$folder/git\", tag: \"v1\" }, caps: [.Stdio] }] }" | sed 's/, deps/\n deps/' >package.blood
    blood pkg lock
    echo '(ns inside.cart (:require [inside.shop :refer [halves]])) (defn main [] (println (reduce + (halves [8 40])) {:a 1}))' >cart.bloonk
    [ "$("$bloonk" run cart.bloonk)" = '12 {:a 1}' ] && [ "$(echo '(count (halves [1 2]))' | "$bloonk" repl cart.bloonk)" = 2 ] && [ ! -e bloonk_data.blood ] || return 1
    # The two commands above compile only what they need, and not the functions that print.
    blood check
}

# Channels mean the same as in the real `core.async`.
core_async='{:deps {org.clojure/core.async {:mvn/version "1.6.681"}}}'
random_channels() { clojure -Sdeps "$core_async" -M test/channels.clj ./bloonk "$1" 34; }
page_channels() { clojure -Sdeps "$core_async" -M test/channels.clj test/play.mjs "$1" 54; }
wasm_channels() { clojure -Sdeps "$core_async" -M test/channels.clj ./bloonk "$1" 34 wasm; }

# What a channel of Bloonk does and one of Clojure does not: no function waits for ever.
channels() {
    folder=$(own_folder test/channels.bloonk)
    ./bloonk test "$folder/channels.bloonk"
}

# The same for a channel with a transducer: where a failure goes, and when its task ends.
flows() {
    folder=$(own_folder test/flows.bloonk)
    ./bloonk test "$folder/flows.bloonk"
}

# `for` with types, services and lists with no end.
loops() {
    folder=$(own_folder test/loops.bloonk)
    ./bloonk test "$folder/loops.bloonk"
}

# What the program around a sandbox sees.
sandbox() {
    folder=$(own_folder test/sandbox.bloonk)
    ./bloonk test "$folder/sandbox.bloonk"
}

# Code that wants to stop, to crash or to fill the program around it. A `run` would be slow here.
attacks() {
    folder=$(own_folder test/attacks.bloonk)
    ./bloonk build "$folder/attacks.bloonk" -o "$folder/attacks" || return 1
    got=$("$folder/attacks" 2>&1)
    [ "$got" = '187 functions: {:ok 182, the code needs more memory than it can have 5}
187 functions with no end' ] || { echo "$got"; return 1; }
}

# Transactions mean the same as in Clojure.
random_refs() { clojure -M test/refs.clj ./bloonk "$1" 25; }

refs() {
    folder=$(own_folder test/refs.bloonk)
    ./bloonk test "$folder/refs.bloonk"
}

# The program behind the REPL of the web page is the one that `docs/build.sh` makes from this code.
page_program() { docs/build.sh "$logs/play.wasm" && cmp "$logs/play.wasm" docs/play.wasm; }

# Programs give the same output as WebAssembly, and what cannot work there is refused.
as_wasm() {
    folder=$(mktemp -d "$logs/XXXXXX")
    echo 'Package { name: "examples" }' >"$folder/package.blood"
    for name in daily failures services channels agent tasks lines; do cp "examples/$name.bloonk" "$folder/"; done
    for name in daily failures services channels agent; do
        ./bloonk build "$folder/$name.bloonk" --target wasm -o "$folder/$name.wasm" || return 1
        got=$(node test/wasm.mjs "$folder/$name.wasm" </dev/null 2>&1)
        [ "$got" = "$(./bloonk run "$folder/$name.bloonk" 2>/dev/null </dev/null)" ] || { echo "$name: $got"; return 1; }
    done
    if got=$(./bloonk build "$folder/tasks.bloonk" --target wasm 2>&1); then echo "race was accepted"; return 1; fi
    case $got in *'`race` needs more than one thread'*'tasks.bloonk:38:12'*) ;; *) echo "$got"; return 1 ;; esac
    if got=$(./bloonk build "$folder/lines.bloonk" --target wasm -o "$folder/lines.wasm" 2>&1); then echo "files were accepted"; return 1; fi
    case $got in *'undefined symbol'*'in WebAssembly, a program has text in and out'*) ;; *) echo "$got"; return 1 ;; esac
}

# Each kind of code around a wait does the same with one thread.
one_thread() {
    folder=$(mktemp -d "$logs/XXXXXX")
    cp test/machine/*.bloonk "$folder/"
    echo 'Package { name: "machine" }' >"$folder/package.blood"
    want=$(./bloonk run "$folder/main.bloonk") && ./bloonk build "$folder/main.bloonk" --target wasm -o "$folder/main.wasm" || return 1
    got=$(node test/wasm.mjs "$folder/main.wasm" </dev/null 2>&1)
    case $want in *'the last word') ;; *) echo "$want"; return 1 ;; esac
    [ "$got" = "$want" ] || { echo "want: $want"; echo "got: $got"; return 1; }
}

# The REPL of the web page means the same as real Clojure too.
page_session() { clojure -M test/repl.clj test/play.mjs "$1" 40; }
page_expressions() { clojure -M test/random.clj test/play.mjs "$1" 300; }

# Random programs mean the same in Bloonk and in real Clojure. Each seed is a new set of programs.
random_expressions() { clojure -M test/random.clj ./bloonk "$1" 80; }
random_formats() { clojure -M test/format.clj ./bloonk "$1" 1500; }
random_programs() { clojure -M test/programs.clj ./bloonk "$1" 12; }

# What the random programs found once stays right.
found() {
    folder=$(own_folder test/found.bloonk)
    ./bloonk test "$folder/found.bloonk" && [ "$(./bloonk run "$folder/found.bloonk")" = '1
2
{:items [2]}
3
0
true' ]
}

# `main` shows what is wrong with the data.
bad_data() {
    folder=$(own_folder examples/users.bloonk)
    if got=$(./bloonk run "$folder/users.bloonk" 2>&1); then echo "bad data was accepted"; return 1; fi
    case $got in *'`:age`: wanted a value that fits the rule of `Age`, found `200`'*) ;; *) echo "$got"; return 1 ;; esac
}

job embedded embedded
job unit-tests blood test
job build blood build bloonk.main -o bloonk
# The tests in these files have no Blood calls, so real Clojure must agree.
for name in sum numbers collections edn functions macros daily failures tasks text orders refs methods records lazy transducers; do
    job "clojure-$name" clojure -M test/clojure.clj "examples/$name.bloonk"
done
job clojure-channels clojure -Sdeps "$core_async" -M test/clojure.clj examples/channels.bloonk
finish

printf ' x \n\n y\n' >"$logs/note"
job check blood check
job sum example sum 55
job hello example hello 'Hello, world!'
job numbers example numbers
job collections example collections
job shapes example shapes 'Ann is 42 next year
area: 12'
job edn example edn 'Hi, Ann!
{:name Ann, :age 42, :langs [:clojure :blood]}'
job services example services 'first time
again: hi Ann'
job agent example agent 'one two!
this path is not for you'
job sandbox sandbox
job attacks attacks
job failures example failures '41
checked 41
no: an age cannot be negative
checked -1'
job tasks example tasks '[1 4 9 16]
:fast
:too-late'
job core-macros core_file macros
job core-functions core_file functions
job changed-macro changed_macro
job macros example macros 'a macro made this'
job two-files two_files
job blood-files blood_files
job daily example daily 'apple 3
pear 5'
job orders example orders 'Ann pays 8
Bo pays 5'
job functions example functions '[11 12 13]'
job methods example methods 'Hi, Ann!
3.14    10|'
job records example records '12 a circle of 2
#demo.records.User{:name Ann, :age 42}'
job lazy example lazy '[2 3 5 7 11 13 17 19 23 29]
steps from 27: 111'
job transducers example transducers '{ann 8, bo 2}
[ann bo]'
job text-example example text 'art-text
Hi, friend Ann! You gave us 1 facts.'
job users example users
job bad-data bad_data
job at-once at_once
job model-of-the-lock core_model at-once commands-at-once 2
job model-of-the-editors core_model stop-line stop-line 1
job model-of-the-channels core_model channels channels 6
job model-of-the-refs core_model refs refs 3
job model-of-mult core_model mult mult 7
job model-of-the-steps core_model chan-flow chan-flow 8
job found found
job refs-too refs
job refs example refs ':done
not enough money
{:ann 70, :bob 80}'
job channels-too channels
job flows flows
job loops loops
job channels example channels '4950 [1 4 9]
:answer :too-late'
job editor editor
job dev test/dev.sh ./bloonk
job skills node test/skills.mjs ./bloonk
job repl repl_session
job page-program page_program
job forms clojure -M test/random.clj ./bloonk test/forms.clj
job page-forms clojure -M test/random.clj test/play.mjs test/forms.clj
job as-wasm as_wasm
job inside inside
job inside-refused inside_refused
job inside-and-files inside_and_files
job inside-forms clojure -M test/random.clj inside test/forms.clj
job one-thread one_thread
for seed in ${SEEDS:-1 2 3}; do
    job "expressions-$seed" random_expressions "$seed"
    job "programs-$seed" random_programs "$seed"
    job "formats-$seed" random_formats "$seed"
    job "session-$seed" random_session "$seed"
    job "channels-$seed" random_channels "$seed"
    job "refs-$seed" random_refs "$seed"
    job "inside-$seed" random_inside "$seed"
    job "page-session-$seed" page_session "$seed"
    job "page-expressions-$seed" page_expressions "$seed"
    job "page-channels-$seed" page_channels "$seed"
    job "page-lines-$seed" node test/page_lines.mjs "$seed" 2000
    job "wasm-channels-$seed" wasm_channels "$seed"
done
job proved proved
job wrong-model wrong_model
job lines example lines 'x
y' -- "$logs/note"
for file in test/refused/*.bloonk; do job "$(basename "$file" .bloonk)" refused "$file"; done
finish
echo "all good"
