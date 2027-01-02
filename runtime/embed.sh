#!/bin/sh
# Writes `text/*.blood`: the runtime as constants, because Blood cannot put a file into a program.
# Run it after each change in this folder. With a folder name, it writes there.
set -eu
cd "$(dirname "$0")"
out=${1:-text}
mkdir -p "$out"
for name in data dict record lazy flow derive edn function atom pattern string math pprint core format channel chan_tasks mult chan_flow count machine traffic codes handler cost count_steps lazy_steps lent given plain trace held heap trie table grow held_core refs; do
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
    for name in functions libraries; do sed '1,/^namespace /d' ../core/$name.blood; done
    echo '"###;'
    echo
    echo '/// The same functions as Bloonk code, for the REPL of the website.'
    echo 'pub const CORE_FUNCTIONS: str = r###"'
    cat ../core/functions.bloonk
    echo '"###;'
    echo
    echo 'pub const CORE_LIBRARIES: str = r###"'
    sed '1,/^$/d' ../core/libraries.bloonk
    echo '"###;'
} >"$out/functions.blood"
# The first line of each public name. The compiler looks at them for each call.
{
    echo '/// Made by `runtime/embed.sh`: do not change it here.'
    echo 'namespace bloonk'
    echo
    echo '/// The line that defines `path` in the runtime. Empty when it has no such name.'
    echo 'priv fn runtime_signature(path: str) -> str {'
    echo '    match path["bloonk.data.".len()..] {'
    for name in data dict record lazy flow derive edn function atom pattern string math pprint core format channel chan_tasks mult chan_flow count machine traffic codes held heap trie table grow held_core refs; do cat $name.blood; done | cat - ../core/functions.blood ../core/libraries.blood | awk '
        function give() { if (sig != "") printf "        \"%s\" => \"%s\",\n", name, sig; sig = "" }
        /^    fails \{ bloonk\.data\.Bad \}/ { if (sig != "" && open) sig = sig " fails { Bad }" }
        { give() }
        /^pub fn [A-Za-z_0-9]*\./ { next }
        /^pub (fn|enum|struct) / {
            name = $3; sub(/[^A-Za-z_0-9].*/, "", name)
            sig = $0; open = 0
            if (match(sig, / fails { (Bad|std\.NotFound) }/)) sig = substr(sig, 1, RSTART + RLENGTH - 1)
            else { at = index(sig, " {"); if (at) sig = substr(sig, 1, at - 1); else open = 1 }
            gsub(/\\/, "\\\\", sig); gsub(/"/, "\\\"", sig); gsub(/\$/, "$$", sig)
        }
        END { give() }'
    echo '        _ => "",'
    echo '    }'
    echo '}'
} >"$out/signatures.blood"
# The part of the compiler that a program with a `sandbox` needs, see `compiler/guest.blood`.
{
    echo '/// Made by `runtime/embed.sh`: do not change it here.'
    echo 'namespace bloonk'
    echo
    echo 'pub const RUNTIME_GUEST: str = r####"'
    ls ../compiler/*.blood | grep -v -E '_tests|play_main' |
        xargs sh -c 'awk -v from=run_guest -f reach.awk "$@"' sh "$out/signatures.blood" "$out/functions.blood" | cat -s
    echo '"####;'
    echo
    echo 'pub const RUNTIME_MACROS: str = r####"'
    sed '1,/^namespace /d' ../core/macros.blood
    echo '"####;'
} >"$out/guest.blood"
# The functions that code inside of a Blood file can call, see `compiler/inside.blood`.
{
    echo '/// Made by `runtime/embed.sh`: do not change it here.'
    echo 'namespace bloonk'
    echo
    echo 'priv fn runtime_def(mut b: std.meta.Builder, path: str) -> Option<std.meta.Def> {'
    echo '    if !path.starts_with("bloonk.data.") { return .None }'
    echo '    .Some(match path["bloonk.data.".len()..] {'
    for name in data dict record lazy flow edn function pattern string math pprint core format; do cat $name.blood; done | cat - ../core/functions.blood ../core/libraries.blood |
        sed -n -e '/^pub fn bloonk_fn_/d' -e 's/^pub fn \([a-z_A-Z0-9]*\)[(<].*/        "\1" => quote { bloonk.data.\1 },/p'
    echo '        _ => return .None,'
    echo '    })'
    echo '}'
} >"$out/definitions.blood"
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
# The page of `bloonk dev --page`, see `compiler/watch.blood`.
{
    echo '/// Made by `runtime/embed.sh`: do not change it here.'
    echo 'namespace bloonk'
    echo
    echo 'priv const WATCH_PAGE: str = r###"'
    cat ../compiler/watch.html
    echo '"###;'
} >"$out/watch.blood"
# What `(doc map)` and an editor say, see `compiler/docs.blood`.
{
    echo '/// Made by `runtime/embed.sh`: do not change it here.'
    echo 'namespace bloonk'
    echo
    echo 'pub const DOCS: str = r###"'
    grep '^{' ../core/docs.clj
    echo '"###;'
} >"$out/docs.blood"
