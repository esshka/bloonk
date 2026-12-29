#!/bin/sh
# Runs every check. Checks that do not depend on each other run at the same time.
set -eu
cd "$(dirname "$0")/.."
PATH="$HOME/.blood/bin:$PATH"
logs=$(mktemp -d)
trap 'rm -rf "$logs"' EXIT

# job NAME COMMAND...: runs in the background and keeps its output and its result.
job() {
    name=$1
    shift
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

prints() {
    want=$1
    shift
    got=$("$@")
    [ "$got" = "$want" ] || { echo "want: $want"; echo "got: $got"; return 1; }
}

job unit-tests blood test
job build blood build bloonk.main -o bloonk
# These two have no Blood calls in their tests, so real Clojure must agree.
job clojure-sum clojure -M test/clojure.clj examples/sum.bloonk
job clojure-numbers clojure -M test/clojure.clj examples/numbers.bloonk
finish

# One after the other: they write into one package.
blood check
./bloonk test examples/sum.bloonk
./bloonk test examples/numbers.bloonk
./bloonk test examples/lines.bloonk
prints 55 ./bloonk run examples/sum.bloonk
prints 'Hello, world!' ./bloonk run examples/hello.bloonk
printf ' x \n\n y\n' >"$logs/note"
prints 'x
y' ./bloonk run examples/lines.bloonk -- "$logs/note"
echo "all good"
