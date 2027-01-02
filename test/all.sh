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

# prints WANT COMMAND...: the command prints WANT and ends well.
prints() {
    want=$1
    shift
    got=$("$@") || { echo "exit $?: $got"; return 1; }
    [ "$got" = "$want" ] || { echo "want: $want"; echo "got: $got"; return 1; }
}

# example NAME [WANT [ARGS...]]: its tests pass, and `run` prints WANT.
example() {
    folder=$(own_folder "examples/$1.bloonk")
    if grep -q '(deftest' "examples/$1.bloonk"; then ./bloonk test "$folder/$1.bloonk" || return 1; fi
    [ $# -gt 1 ] || return 0
    file="$folder/$1.bloonk"
    want=$2
    shift 2
    prints "$want" ./bloonk run "$file" "$@"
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

# When Blood cannot load the package, the file stays, and the command fails.
core_stays() {
    folder=$(mktemp -d "$logs/XXXXXX")
    echo 'Package { name: "m" }' >"$folder/package.blood"
    echo '(ns bloonk.data) (defn f [s] (my.lib/trim s))' >"$folder/tools.bloonk"
    ./bloonk macros "$folder/tools.bloonk" && cp "$folder/tools.blood" "$folder/kept" || return 1
    printf 'namespace m.wrong\nfn f() { nope() }\n' >"$folder/wrong.blood"
    if ./bloonk macros "$folder/tools.bloonk"; then echo "this was accepted"; return 1; fi
    diff "$folder/kept" "$folder/tools.blood"
}

# A changed macro runs in its new form, and not from the program that was built before.
changed_macro() {
    folder=$(own_folder examples/macros.bloonk)
    prints 'a macro made this' ./bloonk run "$folder/macros.bloonk" || return 1
    sed 's/nil (do ~@body)/nil "changed"/' examples/macros.bloonk >"$folder/macros.bloonk"
    prints changed ./bloonk run "$folder/macros.bloonk"
}

# A project from somebody else brings no program that Bloonk runs, and no link to a folder that the REPL empties.
strange_project() {
    folder=$(own_folder examples/macros.bloonk)
    ./bloonk check "$folder/macros.bloonk" && echo 1 | ./bloonk repl "$folder/macros.bloonk" || return 1
    found=$(find "$folder/.blood" -type f -perm +111 ! -name '*.dylib' ! -name '*.so')
    [ -z "$found" ] || { echo "programs in the project: $found"; return 1; }
    mkdir "$folder/mine" && echo x >"$folder/mine/keep" && rm -rf "$folder/.blood/bloonk/repl-1" && ln -s "$folder/mine" "$folder/.blood/bloonk/repl-1"
    if echo 1 | ./bloonk repl "$folder/macros.bloonk" >"$folder/said" 2>&1; then echo "the link was accepted"; return 1; fi
    grep -q 'a link to another folder' "$folder/said" && [ -e "$folder/mine/keep" ]
}

# One command works on a file and all files that it needs.
two_files() {
    folder=$(mktemp -d "$logs/XXXXXX")
    cp -R test/two_files/. "$folder/"
    ./bloonk test "$folder/main.bloonk" && prints 'Ann!
Bo!' ./bloonk run "$folder/main.bloonk" -- Ann Bo || return 1
    # A mistake in the other file shows the line there.
    sed 's/(\* 2 n)/(when)/' test/two_files/lib/my-macros.bloonk >"$folder/lib/my-macros.bloonk"
    if got=$(./bloonk check "$folder/main.bloonk" 2>&1); then echo "this was accepted"; return 1; fi
    case $got in *'my-macros.bloonk:10:17'*) ;; *) echo "$got"; return 1 ;; esac
}

# A method can be in another file than its `defmulti` or its protocol, and only the files that a program needs count for it.
open_files() {
    folder=$(mktemp -d "$logs/XXXXXX")
    cp -R test/open_files/. "$folder/"
    bloonk="$PWD/bloonk"
    want='9 [:a-vector :my-symbol] [:my-round :my-round :flat #{2} :text]
7
[square 4 a dot nothing thing 7] hi 5
a square of 6
[4 :some :one-shape] [true false] 1 nil
true false true
[a box with thing 7 too: a box with thing 1] yo, too: 5'
    [ "$(./bloonk run "$folder/main.bloonk")" = "$want" ] && [ "$(./bloonk run "$folder/other.bloonk")" = '[:other 3] :none false' ] && [ "$(./bloonk run "$folder/main.bloonk")" = "$want" ] || return 1
    # The tests of `main.bloonk` call this file too, but they belong to another program.
    got=$(./bloonk test "$folder/lib/my-shapes.bloonk") || { echo "$got"; return 1; }
    case $got in *'picked=1'*) ;; *) echo "$got"; return 1 ;; esac
    ./bloonk build "$folder/main.bloonk" --target wasm -o "$folder/main.wasm" && [ "$(node test/wasm.mjs "$folder/main.wasm" </dev/null)" = "$want" ] || return 1
    ./bloonk test "$folder/main.bloonk" || return 1
    (cd "$folder" && "$bloonk" repl main.bloonk <session.txt 2>&1) | diff test/open_files/answers.txt - || return 1
    # The method is gone, and the file that `main.bloonk` made does not stop a command on another one.
    sed '/name-of/d' test/open_files/lib/squares.bloonk >"$folder/lib/squares.bloonk"
    [ "$(./bloonk run "$folder/lib/squares.bloonk")" = 4 ]
}

# Traits of Bloonk and of Blood, for types of both, in a program of three files.
trait_files() {
    folder=$(mktemp -d "$logs/XXXXXX")
    cp -R test/trait_files/. "$folder/"
    bloonk="$PWD/bloonk"
    want='250 500 30 8
900 40 5 **
125 [no half {:price 4}]'
    [ "$(./bloonk run "$folder/main.bloonk")" = "$want" ] || return 1
    ./bloonk build "$folder/main.bloonk" --target wasm -o "$folder/main.wasm" && [ "$(node test/wasm.mjs "$folder/main.wasm" </dev/null)" = "$want" ] || return 1
    (cd "$folder" && "$bloonk" repl main.bloonk <session.txt 2>&1) | diff test/trait_files/answers.txt -
}

# Two programs give one function other methods, at the same time.
two_programs() {
    folder=$(mktemp -d "$logs/XXXXXX")
    echo 'Package { name: "m" }' >"$folder/package.blood"
    echo '(ns m.s) (defmulti area :k) (defn both [x] [(area x) (area x)])' >"$folder/s.bloonk"
    echo '(ns m.a (:require [m.s :as s])) (defmethod s/area :x [_] 1) (defmethod s/area :default [_] :a) (defn main [] (println "a" (s/both {:k :x}) (s/area {:k 2})))' >"$folder/a.bloonk"
    echo '(ns m.b (:require [m.s :as s])) (defmethod s/area :x [_] 2) (defn main [] (println "b" (s/both {:k :x}) (try (s/area {:k 2}) (catch Exception e :none))))' >"$folder/b.bloonk"
    for i in 1 2; do
        ./bloonk run "$folder/a.bloonk" >"$folder/a$i" 2>/dev/null &
        ./bloonk run "$folder/b.bloonk" >"$folder/b$i" 2>/dev/null &
    done
    wait
    [ "$(cat "$folder/a1" "$folder/a2" "$folder/b1" "$folder/b2")" = 'a [1 1] :a
a [1 1] :a
b [2 2] :none
b [2 2] :none' ]
}

# Files that need each other get their signatures from each other.
circle() {
    folder=$(mktemp -d "$logs/XXXXXX")
    echo 'Package { name: "m" }' >"$folder/package.blood"
    echo '(ns demo.a (:require [demo.b :as b])) (defn k [n] (+ n 1)) (defn f [m] (if (:go m) (b/g m) m))' >"$folder/a.bloonk"
    echo '(ns demo.b (:require [demo.a :as a])) (defn g [m] (assoc m :x (a/k (:y m))))' >"$folder/b.bloonk"
    echo '(ns demo.c (:require [demo.a :as a])) (defn main [] (println (a/f {:go 1 :y 2}) (helper 1)))' >"$folder/c.bloonk"
    # A file in Blood can have the namespace of another file.
    printf 'namespace demo.c\npub fn helper(n: i64) -> i64 { n + 1 }\n' >"$folder/helper.blood"
    [ "$(./bloonk run "$folder/c.bloonk")" = '{:go 1, :y 2, :x 3} 2' ]
}

# After a mistake, the last good Blood files come back. A command that dies leaves no program that does nothing.
last_good() {
    folder=$(mktemp -d "$logs/XXXXXX")
    echo 'Package { name: "m" }' >"$folder/package.blood"
    echo '(ns m.lib) (defn save [x] {:needs [std.sys.Stdio] :fails [std.sys.IoError]} (println "saved" x))' >"$folder/lib.bloonk"
    echo '(ns m.main (:require [m.lib :as l])) (defn main [] (l/save 1))' >"$folder/main.bloonk"
    ./bloonk run "$folder/main.bloonk" || return 1
    cp "$folder/main.blood" "$folder/main.good" && cp "$folder/lib.blood" "$folder/lib.good"
    cp "$folder/main.bloonk" "$folder/main.old"
    # Bloonk finds the first mistake, and Blood the second one.
    for bad in '(if-let [a (+ 1 2)] a 2)' '(nope 1)'; do
        { cat "$folder/main.old"; echo "(defn bad [] $bad)"; } >"$folder/main.bloonk"
        if ./bloonk check "$folder/main.bloonk"; then echo "this was accepted"; return 1; fi
        cmp "$folder/main.blood" "$folder/main.good" && cmp "$folder/lib.blood" "$folder/lib.good" || return 1
    done
    rm "$folder/main.blood" "$folder/lib.blood"
    if ./bloonk check "$folder/main.bloonk"; then echo "this was accepted"; return 1; fi
    if [ -e "$folder/main.blood" ] || [ -e "$folder/lib.blood" ]; then echo "an unfinished file is still there"; return 1; fi
    cp "$folder/main.old" "$folder/main.bloonk"
    ./bloonk run "$folder/main.bloonk" &
    victim=$!
    for _ in $(seq 1000); do if grep -q 'assert false' "$folder/main.blood" 2>/dev/null; then kill -9 $victim; break; fi; sleep 0.01; done
    wait $victim && { echo "the command did not die"; return 1; }
    if (cd "$folder" && blood run m.main.main); then echo "the unfinished program looks right"; return 1; fi
    [ "$(./bloonk run "$folder/main.bloonk")" = 'saved 1' ]
}

# Old Blood code of a file that is gone does not answer for it.
gone_file() {
    folder=$(mktemp -d "$logs/XXXXXX")
    echo 'Package { name: "m" }' >"$folder/package.blood"
    echo '(ns m.my-tools) (defn twice [x] (* 2 x))' >"$folder/tools.bloonk"
    echo '(ns m.main (:require [m.my-tools :as t])) (defn main [] (println (t/twice 2)))' >"$folder/main.bloonk"
    ./bloonk check "$folder/main.bloonk" || return 1
    mv "$folder/tools.bloonk" "$folder/new.bloonk"
    [ "$(./bloonk run "$folder/main.bloonk")" = 4 ] || return 1
    echo '(ns m.my-tools) (defn thrice [x] (* 3 x))' >"$folder/new.bloonk"
    if got=$(./bloonk check "$folder/main.bloonk" 2>&1); then echo "the old code answers"; return 1; fi
    case $got in *'unbound_name: m.my_tools.twice'*) ;; *) echo "$got"; return 1 ;; esac
    rm "$folder/new.bloonk"
    if got=$(./bloonk check "$folder/main.bloonk" 2>&1); then echo "this was accepted"; return 1; fi
    case $got in *'there is no `.bloonk` file with `(ns m.my-tools)`'*'main.bloonk:1:23'*) ;; *) echo "$got"; return 1 ;; esac
}

# Some hundred methods, whose tests would be inside of each other, and a long chain of tags.
many_methods() {
    folder=$(mktemp -d "$logs/XXXXXX")
    echo 'Package { name: "m" }' >"$folder/package.blood"
    awk 'BEGIN {
        print "(ns m.main) (defprotocol P (f [x])) (defmulti g identity) (defmethod g :default [_] :none) (extend-type Object P (f [_] :object))"
        for (i = 0; i < 1000; i++) printf "(defrecord R%d [] P (f [_] %d)) (defmethod g [%d] [_] %d)\n", i, i, i, i
        print "(derive ::a ::b) (defmethod g [::b] [_] :tag) (defmulti h identity) (defmethod h ::t1400 [_] :top)"
        for (i = 0; i < 1500; i++) printf "(derive ::t%d ::t%d)\n", i, i + 1
        print "(defn main [] (println (h ::t3) (isa? ::t1 ::t0) (isa? ::t1 ::t1500) (count (descendants ::t1500)) (count (ancestors ::t700)))"
        print "(println (g [::a]) (f (->R0)) (f (->R999)) (f 1) (g [0]) (g [999]) (g [1000])))"
    }' >"$folder/main.bloonk"
    [ "$(./bloonk run "$folder/main.bloonk")" = ':top false true 1500 800
:tag 0 999 :object 0 999 :none' ]
}

random_methods() { clojure -M test/methods.clj ./bloonk "$1" 20; }
page_methods() { clojure -M test/methods.clj test/play.mjs "$1" 20; }
random_files() { clojure -M test/files.clj ./bloonk "$1" 4; }
wasm_files() { clojure -M test/files.clj ./bloonk "$1" 1 wasm; }

# A Blood file can name plain data before any `.bloonk` file needed it, also in the first command on a package.
blood_files() {
    for command in run test repl; do
        folder=$(mktemp -d "$logs/XXXXXX")
        cp -R test/blood_files/. "$folder/"
        case $command in
            run) prints 'total: 360' ./bloonk run "$folder/cart.bloonk" || return 1 ;;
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
        { ./bloonk run "$folder/a.bloonk" 2>/dev/null || echo "exit $?"; } >"$folder/a$i" &
        { ./bloonk run "$folder/b.bloonk" 2>/dev/null || echo "exit $?"; } >"$folder/b$i" &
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
    blood test app && blood check && prints '2 4
3 9
end 4
end -4
-1

| :name | :count |
|-------+--------|
|   tea |      2 |
{:rows 1, :size 3.0}
5
6
early
end 2
[10, 12]' blood run inside.shop.main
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
    prints '12 {:a 1}' "$bloonk" run cart.bloonk && [ "$(echo '(count (halves [1 2]))' | "$bloonk" repl cart.bloonk)" = 2 ] && [ ! -e bloonk_data.blood ] || return 1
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

# A task in another file takes the steps of the clause that starts it. In a program with no such clause, its code stays as it was.
sandbox_files() {
    folder=$(mktemp -d "$logs/XXXXXX")
    echo 'Package { name: "m" }' >"$folder/package.blood"
    echo '(ns m.lib) (defn inner [code :- str] (sandbox code {:steps 50000000})) (defn all [code :- str] {:needs [std.tasks.Tasks]} (pmap (fn [x :- str] (inner x)) [code code]))' >"$folder/lib.bloonk"
    printf "%s\n" '(ns m.main (:require [m.lib :as l])) (defn run [code :- str steps :- i64] {:needs [std.tasks.Tasks]} (try (sandbox code {:steps steps} (:all [c :- str] (l/all c))) (catch Exception e (ex-message e)))) (defn main [] (let [code "(perform :all \"(reduce + (range 1000))\")"] (println (run code 100000) (run code 20000))))' >"$folder/main.bloonk"
    echo '(ns m.plain (:require [m.lib :as l])) (defn main [] (println (l/all "(+ 1 2)")))' >"$folder/plain.bloonk"
    prints '[499500 499500] the code needs more steps than it can have' ./bloonk run "$folder/main.bloonk" && grep -q task_turn "$folder/lib.blood" || return 1
    prints '[3 3]' ./bloonk run "$folder/plain.bloonk" && ! grep -q task_turn "$folder/lib.blood"
}

# Code that wants to stop, to crash or to fill the program around it. A `run` would be slow here.
attacks() {
    folder=$(own_folder test/attacks.bloonk)
    ./bloonk build "$folder/attacks.bloonk" -o "$folder/attacks" || return 1
    prints '213 functions: {:ok 208, the code needs more memory than it can have 5}
213 functions with no end' sh -c '"$0" 2>&1' "$folder/attacks"
}

# What `finally`, `defer` and the end of a layer do.
effects() {
    folder=$(own_folder test/effects.bloonk)
    ./bloonk test "$folder/effects.bloonk"
}

# A model that proves nothing does not pass.
weak_models() {
    folder=$(own_folder test/weak_models.bloonk)
    if got=$(./bloonk test "$folder/weak_models.bloonk" 2>&1); then echo "the weak models passed"; return 1; fi
    for want in 'blocked: no step leaves the start' 'same: no step leaves the start' 'cut: when `guard` is false, there are more than 4 states' 'passed=4 failed=3'; do
        case $got in *"$want"*) ;; *) echo "want: $want"; echo "$got"; return 1 ;; esac
    done
}

# Transactions mean the same as in Clojure.
random_refs() { clojure -M test/refs.clj ./bloonk "$1" 25; }

refs() {
    folder=$(own_folder test/refs.bloonk)
    ./bloonk test "$folder/refs.bloonk"
}

# The program behind the REPL of the web page is the one that `docs/build.sh` makes from this code.
page_program() { docs/build.sh "$logs/play.wasm" && cmp "$logs/play.wasm" docs/play.wasm; }

# A small WebAssembly program has no code for the kinds of data that it does not use.
small_wasm() {
    folder=$(mktemp -d "$logs/XXXXXX")
    echo 'Package { name: "m" }' >"$folder/package.blood"
    for data in '[1 2]' '{:a 1}'; do
        echo "(ns m.main) (defn same [x] x) (defn main [] (println (same $data)))" >"$folder/main.bloonk"
        ./bloonk build "$folder/main.bloonk" --target wasm -o "$folder/main.wasm" && prints "$data" node test/wasm.mjs "$folder/main.wasm" || return 1
        size=$(wc -c <"$folder/main.wasm")
        [ "$size" -lt 65000 ] || { echo "$data needs $size bytes"; return 1; }
    done
}

# Programs give the same output as WebAssembly, and what cannot work there is refused.
as_wasm() {
    folder=$(mktemp -d "$logs/XXXXXX")
    echo 'Package { name: "examples" }' >"$folder/package.blood"
    for name in daily failures services channels agent libraries tasks lines; do cp "examples/$name.bloonk" "$folder/"; done
    for name in daily failures services channels agent libraries; do
        ./bloonk build "$folder/$name.bloonk" --target wasm -o "$folder/$name.wasm" || return 1
        got=$(node test/wasm.mjs "$folder/$name.wasm" </dev/null 2>&1; echo "exit $?")
        [ "$got" = "$(./bloonk run "$folder/$name.bloonk" 2>/dev/null </dev/null; echo "exit $?")" ] || { echo "$name: $got"; return 1; }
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
    case $want in *'the last word') ;; *) echo "$want"; return 1 ;; esac
    prints "$want" sh -c 'node test/wasm.mjs "$0" 2>&1' "$folder/main.wasm" </dev/null
}

# The REPL of the web page means the same as real Clojure too.
page_session() { clojure -M test/repl.clj test/play.mjs "$1" 40; }
page_expressions() { clojure -M test/random.clj test/play.mjs "$1" 300; }

# Random programs mean the same in Bloonk and in real Clojure. Each seed is a new set of programs.
random_expressions() { clojure -M test/random.clj ./bloonk "$1" 80; }
random_formats() { clojure -M test/format.clj ./bloonk "$1" 1500; }
random_prints() { clojure -M test/pprint.clj "$1" "$2" 200; }
random_programs() { clojure -M test/programs.clj ./bloonk "$1" 12; }

# What the random programs found once stays right.
found() {
    folder=$(own_folder test/found.bloonk)
    ./bloonk test "$folder/found.bloonk" && prints '1
2
{:items [2]}
3
0
true
1
:no
y
x nil nil' ./bloonk run "$folder/found.bloonk"
}

# `main` shows what is wrong with the data.
bad_data() {
    folder=$(own_folder examples/users.bloonk)
    if got=$(./bloonk run "$folder/users.bloonk" 2>&1); then echo "bad data was accepted"; return 1; fi
    case $got in *'`:age`: wanted a value that fits the rule of `Age`, found `200`'*) ;; *) echo "$got"; return 1 ;; esac
}

job embedded embedded
job unit-tests blood test --timeout=300
job time-limit sh -c 'cd verify && blood test mutants_tests.blood'
job build blood build bloonk.main -o bloonk
# The tests in these files have no Blood calls, so real Clojure must agree.
for name in sum numbers collections edn functions macros daily failures tasks text orders refs methods records lazy transducers libraries; do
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
job traits example traits 'cake for 450 and with tax 540
all: 750'
job edn example edn 'Hi, Ann!
{:name Ann, :age 42, :langs [:clojure :blood]}'
job services example services 'first time
again: hi Ann'
job agent example agent 'one two!
this path is not for you'
job sandbox sandbox
job sandbox-files sandbox_files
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
job core-libraries core_file libraries
job core-stays core_stays
job changed-macro changed_macro
job macros example macros 'a macro made this'
job strange-project strange_project
job two-files two_files
job open-files open_files
job trait-files trait_files
job two-programs two_programs
job circle circle
job last-good last_good
job gone-file gone_file
job many-methods many_methods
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
job libraries example libraries '
| :name | :cents | :count |
|-------+--------+--------|
| bread |    200 |      1 |
|   tea |    300 |      2 |
{:never #{3}, :settings {:name "A shop with a long name", :open [8 20]}}'
job text-example example text 'art-text
Hi, friend Ann! You gave us 1 facts.'
job users example users
job bad-data bad_data
job at-once at_once
job model-of-the-lock core_model at-once commands-at-once 2
job model-of-the-editors core_model stop-line stop-line 1
job model-of-the-channels core_model channels channels 7
job model-of-the-refs core_model refs refs 3
job model-of-mult core_model mult mult 7
job model-of-the-steps core_model chan-flow chan-flow 8
job found found
job refs-too refs
job effects effects
job weak-models weak_models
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
job watch node test/watch.mjs ./bloonk
job tab test/tab.sh ./bloonk
job docs clojure -Sdeps "$core_async" -M test/docs.clj ./bloonk
job files test/files.sh ./bloonk
job ends test/ends.sh ./bloonk
job skills node test/skills.mjs ./bloonk
job repl repl_session
job page-js node test/page.mjs
job page-program page_program
job forms clojure -M test/random.clj ./bloonk test/forms.clj
job page-forms clojure -M test/random.clj test/play.mjs test/forms.clj
job as-wasm as_wasm
job small-wasm small_wasm
job inside inside
job inside-refused inside_refused
job inside-and-files inside_and_files
job inside-forms clojure -M test/random.clj inside test/forms.clj
job one-thread one_thread
for seed in ${SEEDS:-1 2 3}; do
    job "expressions-$seed" random_expressions "$seed"
    job "programs-$seed" random_programs "$seed"
    job "formats-$seed" random_formats "$seed"
    job "prints-$seed" random_prints ./bloonk "$seed"
    job "page-prints-$seed" random_prints test/play.mjs "$seed"
    job "session-$seed" random_session "$seed"
    job "methods-$seed" random_methods "$seed"
    job "page-methods-$seed" page_methods "$seed"
    job "files-$seed" random_files "$seed"
    job "wasm-files-$seed" wasm_files "$seed"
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
