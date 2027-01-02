#!/bin/sh
# Writes the Blood package `bloonk` to the folder OUT: the part of the compiler that `@derive(bloonk.Code)` runs, and the code
# behind plain data. It has nothing that uses files, processes or tasks.
# It has no `caps` line: with `caps: []`, Blood refuses code of the user that prints, also when the user grants that right.
# Usage: ./package.sh OUT
set -eu
mkdir -p "$1"
out=$(CDPATH= cd "$1" && pwd)
cd "$(dirname "$0")"
mkdir -p "$out/compiler" "$out/runtime" "$out/core"
for name in adapt analyze chain channel collection dynamic effect emit expand failure flat flow hierarchy infer inside lambda lazy let library lists literal locals multi names node noted open outside part pattern plan plan_pattern proof quote read record ref reify require sandbox service signature task trait types; do
    cp "compiler/$name.blood" "$out/compiler/"
done
for name in atom core data derive dict edn flow format function grow heap held held_core lazy math pattern pprint record refs string table trie text/definitions text/signatures; do cp "runtime/$name.blood" "$out/runtime/"; done
cp core/*.blood "$out/core/"
cp LICENSE "$out/"
version=$(sed -n 's/.*version: "\(.*\)".*/\1/p' package.blood)
printf '/// Bloonk code inside of Blood files, see https://github.com/esshka/bloonk\nPackage {\n    name: "bloonk"\n    version: "%s"\n}\n' "$version" >"$out/package.blood"
