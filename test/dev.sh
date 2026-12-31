#!/bin/sh
# `bloonk dev` answers with the code that is in the files now: after a change, after a mistake, and after an endless loop.
# Usage: test/dev.sh BLOONK
set -u
bloonk="$(cd "$(dirname "$1")" && pwd)/$(basename "$1")"
folder=$(mktemp -d)
cd "$folder" || exit 1
mkdir lib
echo 'Package { name: "dev" }' >package.blood
echo '(ns dev.main (:require [dev.lib.tools :as t])) (defn f [x] (t/g (* x 2)))' >main.bloonk
echo '(ns dev.lib.tools) (defn g [x] (+ x 1))' >lib/tools.bloonk
wrong=0

# expect CODE EXIT WORDS [OPTION..]: `bloonk eval` ends with EXIT, and WORDS are in what it says.
expect() {
    code=$1 exit=$2 words=$3
    shift 3
    got=$("$bloonk" eval main.bloonk "$code" "$@" 2>&1)
    is=$?
    case $got in *"$words"*) ;; *) is="$is, and other words" ;; esac
    [ "$is" = "$exit" ] || { wrong=1; echo "WRONG: $code"; echo "  want: exit $exit, $words"; echo "  got: exit $is, $got"; }
}

# said N WORDS: waits until the server says WORDS N times.
said() {
    for _ in $(seq 600); do
        [ "$(grep -cF "$2" log)" -ge "$1" ] && return
        sleep 0.1
    done
    wrong=1
    echo "WRONG: the server did not say '$2' $1 times"
    cat log
}

expect '(f 1)' 2 'no server runs here'
"$bloonk" dev main.bloonk >log 2>&1 &
server=$!
said 1 'main.bloonk is loaded'
expect '(f 1)' 0 3
expect '(def kept (f 10))' 0 "#'dev.main/kept"
[ "$(echo '(println "out") (f 2)' | "$bloonk" eval main.bloonk)" = 'out
nil
5' ] || { wrong=1; echo "WRONG: code from the input"; }
expect '(f "a")' 1 'failed: wanted a number'
expect '(nope 1)' 1 'unbound_name: nope'

# The question comes before the server can look.
echo '(ns dev.main (:require [dev.lib.tools :as t])) (defn f [x] (t/g (* x 3)))' >main.bloonk
expect '(f 1)' 0 4
expect 'kept' 0 21

# A new file has only its first line.
echo '(ns dev.empty)' >empty.bloonk
[ "$("$bloonk" eval empty.bloonk '(+ 1 2)')" = 3 ] || { wrong=1; echo "WRONG: a file with no code"; }
echo '(ns dev.lib.tools) (defn g [x] (+ x 2))' >lib/tools.bloonk
expect '(f 1)' 0 5

# Nobody asks, and the server says what is wrong. No answer comes from the old code.
echo '(ns dev.main (:require [dev.lib.tools :as t])) (defn f [x] (t/g (* x 4))' >main.bloonk
said 1 'this bracket is never closed'
expect '(f 1)' 1 'the code did not run, because `main.bloonk` has a mistake'
echo '(ns dev.main (:require [dev.lib.tools :as t])) (defn f [x] (t/g (* x 4)))' >main.bloonk
expect '(f 1)' 0 6
expect 'kept' 0 21

expect '(loop [i 0] (if (= i 2) i (recur (if (= i 1) 0 1))))' 3 'stopped after 1 seconds' --timeout 1
expect '[(f 1) kept]' 0 '[6 21]'

kill "$server"
wait "$server" || { wrong=1; echo "WRONG: the server did not end well"; }
[ ! -e .nrepl-port ] || { wrong=1; echo "WRONG: the file with the port is still there"; }
echo 1 >.nrepl-port
expect '(f 1)' 2 'the server is gone'
if [ $wrong = 0 ]; then rm -r "$folder"; echo "all good"; else echo "see $folder"; fi
exit $wrong
