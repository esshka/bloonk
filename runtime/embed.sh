#!/bin/sh
# Writes `text/*.blood`: the runtime as constants, because Blood cannot put a file into a program.
# Run it after each change in this folder. With a folder name, it writes there.
set -eu
cd "$(dirname "$0")"
out=${1:-text}
mkdir -p "$out"
for name in data derive edn function atom pattern string core channel machine held heap trie table grow held_core refs; do
    {
        echo '/// Made by `runtime/embed.sh`: do not change it here.'
        echo 'namespace bloonk'
        echo
        echo "pub const RUNTIME_$(echo $name | tr a-z A-Z): str = r###\""
        sed '1,/^namespace /d' $name.blood
        echo '"###;'
    } >"$out/$name.blood"
done
{
    echo '/// Made by `runtime/embed.sh`: do not change it here.'
    echo 'namespace bloonk'
    echo
    echo 'pub const RUNTIME_FUNCTIONS: str = r###"'
    sed '1,/^namespace /d' ../core/functions.blood
    echo '"###;'
    echo
    echo '/// The same functions as Bloonk code, for the REPL of the website.'
    echo 'pub const CORE_FUNCTIONS: str = r###"'
    cat ../core/functions.bloonk
    echo '"###;'
} >"$out/functions.blood"
{
    echo '/// Made by `runtime/embed.sh`: do not change it here.'
    echo 'namespace bloonk'
    for part in session.blood.in host.blood.in load.c; do
        echo
        echo "pub const REPL_$(echo ${part%%.*} | tr a-z A-Z): str = r###\""
        cat repl/$part
        echo '"###;'
    done
} >"$out/repl.blood"
