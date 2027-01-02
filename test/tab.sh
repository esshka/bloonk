#!/bin/sh
# The Tab key and Ctrl-C of `bloonk repl` in a terminal, which only macOS has: with `expect`, a person seems to be there.
# Usage: test/tab.sh BLOONK
set -eu
bloonk="$(cd "$(dirname "$1")" && pwd)/$(basename "$1")"
[ "$(uname)" = Darwin ] || { echo "no Tab key here"; exit 0; }
folder=$(mktemp -d)
trap 'rm -r "$folder"' EXIT
cp -R "$(dirname "$0")/repl/." "$folder/"
cd "$folder"
BLOONK="$bloonk" TERM=xterm expect -c '
    set timeout 100
    spawn -noecho $env(BLOONK) repl main.bloonk
    proc want {keys words} {
        send -- $keys
        expect {
            -ex $words {}
            default { puts "\nWRONG: no `$words`"; exit 1 }
        }
    }
    want "" "=> "
    want "(t/tri\t" "(t/triple"
    want " 4)\r" "12\r\napp.main=> "
    want "(defn thirty \[x] (* 30 x))\r" "/thirty\r\napp.main=> "
    want "(thir\t" "(thirty"
    want " 1)\r" "30\r\napp.main=> "
    # These names share less than what is there.
    want "(m-\t\t" "max-key"
    want "i\t" "ap-indexed"
    send "\025"
    want "(map-\t" "(map-indexed"
    want " vector nil)\r" "\r\napp.main=> "
    want "(ma\t\t" "mapcat"
    send "\025"
    want "(require (quote \[clojure.set :as set]))\r" "\r\napp.main=> "
    want "(set/un\t" "(set/union"
    want " #{1} #{2})\r" "#{1 2}\r\napp.main=> "
    # Ctrl-C removes all lines that are not complete.
    want "(defn half \[x]\r" ".. "
    want "  (quot \003" "\r\napp.main=> "
    want "(+ 40 2)\r" "\r\n42\r\napp.main=> "
    send "\025:quit\r"
    expect eof
    exit 0
' >said || { cat said; exit 1; }
echo "all good"
