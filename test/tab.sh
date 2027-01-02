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
    # One right after the start of a line that never ends counts too. Then the terminal can still be as it is for writing.
    want "(defn spin \[] (loop \[i 0] (if (= i 2) i (recur (if (= i 1) 0 1)))))\r" "/spin\r\napp.main=> "
    foreach ms {0 0 5 20 400} {
        send "(spin)\r"
        expect "spin)"
        after $ms
        want "\003" "app.main=> "
    }
    # And one while the drafts run, which needs some seconds here.
    for {set i 1} {$i < 9} {incr i} { want "(draft thirty \[x] (loop \[i 0] (if (< i 0) x (recur (inc i)))))\r" "draft $i of thirty\r\napp.main=> " }
    send "(compare-drafts (thirty 1))\r"
    expect "1))"
    after 1500
    send "\003"
    expect {
        -ex "8     no answer" { puts "\nWRONG: the drafts go on"; exit 1 }
        -ex "app.main=> " {}
        default { puts "\nWRONG: no prompt after the drafts"; exit 1 }
    }
    want "(+ 40 3)\r" "\r\n43\r\napp.main=> "
    send "\025:quit\r"
    expect eof
    exit 0
' >said || { cat said; exit 1; }
echo "all good"
