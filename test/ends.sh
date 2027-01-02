#!/bin/sh
# How a REPL ends: it leaves no program behind, does not start again for ever, and shows its values to nobody else.
# Usage: test/ends.sh BLOONK
set -u
bloonk="$(cd "$(dirname "$1")" && pwd)/$(basename "$1")"
folder=$(mktemp -d)
cd "$folder" || exit 1
echo 'Package { name: "ends" }' >package.blood
echo '(ns ends.main) (defn f [x] x)' >main.bloonk
# This code waits for the signal too, and goes on after it.
cat >wait.blood <<'END'
namespace ends.wait
pub fn stay() -> i64 needs { std.sys.Clock, std.sys.Signals } fails { std.sys.IoError } {
    let watcher = std.sys.Signals.open([.Term])?
    defer { let _ = try std.sys.Signals.close(move watcher) }
    for _ in 0..600 { std.sys.Clock.sleep(std.time.millis(100)) }
    1
}
END
endless='(loop [i 0] (if (= i 2) i (recur (if (= i 1) 0 1))))'
work=.blood/bloonk/repl-1
wrong=0
bad() { wrong=1; echo "WRONG: $1"; }

# until_said WORDS: the REPL writes to the file `said`.
until_said() {
    for _ in $(seq 600); do
        grep -qF "$1" said && return
        sleep 0.1
    done
    bad "the REPL did not say '$1'"
}

# A name that EDN cannot have, an end with any code, and a folder that nobody can read.
mkfifo lines
"$bloonk" repl main.bloonk <lines >said 2>&1 &
repl=$!
exec 3>lines
echo '(def n 5) (def k (keyword "a b")) (let [] (std.sys.Process/exit 3))' >&3
echo '[n k :again]' >&3
until_said '[5 :a b :again]'
mkdir closed
chmod 000 closed
echo '(+ n 37)' >&3
until_said 42
chmod 755 closed
case $(ls -ld $work) in drwx------*) ;; *) bad "other users can read the values" ;; esac

# With no place to write, it ends.
chmod 555 $work
echo '(+ 1 2)' >&3
wait $repl && bad "a REPL that cannot write went well"
exec 3>&-
[ "$(grep -c 'starts again' said)" = 2 ] || bad "the REPL started again and again"
chmod 700 $work

# After the end, the values are gone. Also when somebody else ends it.
echo '(def k "a-secret")' | "$bloonk" repl main.bloonk >said 2>&1
grep -rq a-secret $work && bad "the values stay after the end"
"$bloonk" repl main.bloonk <lines >said 2>&1 &
repl=$!
exec 3>lines
echo '(def k "a-secret")' >&3
echo '(do (println "it waits") (ends.wait/stay))' >&3
until_said 'it waits'
sleep 1
host=$(pgrep -P $repl)
kill $repl
wait $repl
kill -0 "$host" 2>/dev/null && bad "the program of the REPL still runs"
grep -rq a-secret $work && bad "the values stay after a stop"
exec 3>&-

# A server that ends in the middle of a line.
"$bloonk" nrepl >log 2>&1 &
server=$!
while [ ! -e .nrepl-port ]; do sleep 0.1; done
"$bloonk" eval main.bloonk '(def k "a-secret")' >said 2>&1
grep -rq a-secret $work || bad "there is no value to remove"
"$bloonk" eval main.bloonk "$endless" >said 2>&1 &
sleep 2
kill $server
wait
grep -rq a-secret $work && bad "the values stay after a stop of the server"

# A REPL whose server is gone, in a line with no end.
"$bloonk" nrepl >log 2>&1 &
server=$!
while [ ! -e .nrepl-port ]; do sleep 0.1; done
"$bloonk" eval main.bloonk '(+ 1 2)' >said 2>&1
repl=$(pgrep -P $server)
"$bloonk" eval main.bloonk "$endless" >said 2>&1 &
sleep 2
kill -9 $server
wait
for _ in $(seq 150); do
    kill -0 "$repl" 2>/dev/null || break
    sleep 0.1
done
if kill -0 "$repl" 2>/dev/null; then bad "a REPL with no server goes on"; kill "$repl"; fi

if [ $wrong = 0 ]; then rm -r "$folder"; echo "all good"; else echo "see $folder"; fi
exit $wrong
