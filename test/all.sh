#!/bin/sh
# Runs every check. Each example must pass on Blood and on real Clojure.
set -eu
cd "$(dirname "$0")/.."
PATH="$HOME/.blood/bin:$PATH"
blood check
blood test
blood build bloonk.main -o bloonk
for f in examples/*.bloonk; do
    ./bloonk test "$f"
    clojure -M test/clojure.clj "$f"
done
test "$(./bloonk run examples/sum.bloonk)" = 55
echo "all good"
