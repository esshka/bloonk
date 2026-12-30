#!/bin/sh
# Makes `play.wasm`, the program behind the REPL of the page. Run it after each change in `compiler/` or `runtime/`.
# With a file name, it writes there. It needs `wasm-ld`: `brew install lld`, or the one that comes with Rust.
set -eu
cd "$(dirname "$0")/.."
PATH="$HOME/.blood/bin:$PATH"
out=${1:-docs/play.wasm}
linker=${BLOOD_WASM_LD:-$(command -v wasm-ld || ls "$HOME"/.rustup/toolchains/*/lib/rustlib/*/bin/gcc-ld/wasm-ld 2>/dev/null | tail -1)}
[ -n "$linker" ] || { echo "docs/build.sh: there is no wasm-ld" >&2; exit 1; }
# Blood asks for 1 MB of stack, and code with many brackets in each other needs more. The last option wins.
work=$(mktemp -d)
trap 'rm -r "$work"' EXIT
printf '#!/bin/sh\nexec "%s" "$@" -z stack-size=16777216\n' "$linker" >"$work/wasm-ld"
chmod +x "$work/wasm-ld"
BLOOD_WASM_LD="$work/wasm-ld" blood build bloonk.play.main --target wasm32-wasip1 --opt s -o "$out"
