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

# expect CODE EXIT WORDS [OPTION..]: `bloonk eval` for `$file` ends with EXIT, and WORDS are in what it says.
file=main.bloonk
expect() {
    code=$1 exit=$2 words=$3
    shift 3
    got=$("$bloonk" eval "$file" "$code" "$@" 2>&1)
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

# A failure tells its place and its values, and the code tells about itself.
echo '(ns dev.main (:require [dev.lib.tools :as t]))
(defn share [x n]
  (/ x n))
(defn shares [xs] (map (fn [n] (share 10 n)) xs))
(defn half [n :- i64] :- i64 {:pre [(> n 0)]} (quot n 2))
(deftest halves (is (= (half 4) 2)) (is (= (t/g 1) 3)))' >main.bloonk
expect '(vec (shares [5 0]))' 1 'failed: a number cannot be divided by zero
  (/ x n) is (/ 10 0)
  at share, main.bloonk:3
      x = 10
      n = 0
  at fn in shares, main.bloonk:4
      n = 0
  at map, item 2 of 2
  at shares, main.bloonk:4
      xs = [5 0]
  at repl:1'
expect '(half -4)' 1 'failed: the `:pre` of `half` is false: (> n 0)
  at half, main.bloonk:5
      n = -4'
expect '(source share)' 0 '; main.bloonk:2
(defn share [x n]
  (/ x n))'
expect '(callers t/g)' 0 'main.bloonk:6  halves  (t/g 1)'
expect '(doc reduce)' 0 'clojure.core/reduce'
expect '(doc nope)' 1 '`nope` is not defined here: `(apropos "nope")` looks for it'
expect '(apropos "sort-")' 0 '(clojure.core/sort-by)'
expect '(dir t)' 0 'g
nil'
expect '(doc half)' 0 '([n :- i64]) :- i64 {:pre [(> n 0)]}'

# The program waits at a failure, also while the files change. Then the `def` and the form after it get their values.
file=wait.bloonk
cat >$file <<'END'
(ns dev.wait (:require [clojure.string :as str]))
(defn share [x n]
  (/ x n))
(defn shares [xs] (map (fn [n] (share 10 n)) xs))
(defn size [path :- str] {:needs [std.sys.Fs] :fails [std.sys.IoError std.Malformed]}
  (let [text (? (std.sys.Fs/read_text path))]
    (quot 100 (count (str/trim text)))))
END
expect '(at share x)' 1 'no program waits here'
expect '(def got (vec (shares [5 0 2]))) (count got)' 1 'The program waits there: `(at share CODE)` sees these names'
expect '(at share [x n])' 0 '[10 0]'
expect '(+ 1 2)' 0 3
sed 's/^  (\/ x n))/  (if (= n 0) 99 (\/ x n)))/' $file >new && mv new $file
expect '(at shares (map (fn [n] (share 10 n)) xs))' 0 '[2 99 5]'
expect '(go-on)' 0 "\`share\` starts again
#'dev.wait/got
3"
expect 'got' 0 '[2 99 5]'
expect '(at share x)' 1 'no program waits here'
# The program remembers what the file said, also when the file is gone.
echo >empty.txt
expect '(size "empty.txt")' 1 '(quot 100 (count (str/trim text))) is (quot 100 0)'
rm empty.txt
expect '(at size text)' 0 '"\n"'
sed 's/(quot 100 (count/(+ 100 (count/' $file >new && mv new $file
expect '(go-on)' 0 "\`size\` starts again
100"
expect '(size "empty.txt")' 1 'failed: empty.txt: No such file or directory
  (std.sys.Fs/read_text path) is (std.sys.Fs/read_text "empty.txt")
  at size, wait.bloonk:'
expect '(go-on "four")' 0 104

# A service with an atom behind it, and a stop of the program. The other file has notes about its questions too.
cat >lib/hits.bloonk <<'END'
(ns dev.lib.hits)
(defservice Hits (add [n :- i64] :- i64))
(deflayer Memory :- Hits {:let [n (atom 0)]} (add [x] (as-number (swap! n + x))))
(defn as-number [x] :- i64 x)
(defn both [] :- i64 {:needs [Hits]} (let [a (Hits/add 2) b (Hits/add 2)] (- b (* 2 a))))
END
cat >hits.bloonk <<'END'
(ns dev.hits (:require [dev.lib.hits :as h]))
(defn share [n :- i64] :- i64 {:needs [h/Hits]} (let [by (h/both)] (quot n by)))
END
file=hits.bloonk
expect '(provide [h/Memory] (share 7))' 1 '(quot n by) is (quot 7 0)
  at share, hits.bloonk:2
      n = 7
      by = 0'
sed 's/(quot n by)/(+ n by)/' $file >new && mv new $file
expect '(go-on)' 0 "\`share\` starts again
7"
file=main.bloonk

# The tests run after a change of the code that they need. The next answer has the news, once.
expect '(run-tests)' 0 '{:pass 1, :fail 0}'
expect '(+ 1 2)' 0 3 # The other file has a REPL of its own now.
"$bloonk" eval lib/tools.bloonk '(g 1)' >out 2>&1
echo '(ns dev.lib.tools) (defn g [x] (+ x 3))' >lib/tools.bloonk
said 1 'main.bloonk: 0 tests pass, 1 fail'
expect '(t/g 1)' 0 '4
bloonk: after the last change, a test fails in `main.bloonk`: halves.'
[ "$("$bloonk" eval main.bloonk '(t/g 1)' 2>&1)" = 4 ] || { wrong=1; echo "WRONG: old news"; }
expect '(run-tests)' 1 'FAILED halves, main.bloonk:6
4 != 3
{:pass 0, :fail 1}'
echo '(ns dev.lib.tools) (defn g [x] (+ x 2))' >lib/tools.bloonk
said 1 'main.bloonk: 1 tests pass, 0 fail'
expect '(t/g 1)' 0 'bloonk: the tests of `main.bloonk` pass again'
# A question does not wait for tests that need a long time.
echo '(ns dev.slow) (deftest slow (std.tasks.sleep (std.time.millis 8000)) (is (= 1 1)))' >slow.bloonk
sleep 1
[ "$("$bloonk" eval main.bloonk '(t/g 1)' --timeout 4 2>&1)" = 3 ] || { wrong=1; echo "WRONG: a question waits for tests"; }
rm slow.bloonk

# A method in another file. The tests of the file with the `defmulti` run without it, and the REPL keeps it.
echo '(ns dev.lib.shapes) (defmulti area :shape) (defn total [xs] (reduce + (map area xs))) (deftest alone (is (thrown? Exception (area {:shape :square}))))' >lib/shapes.bloonk
echo '(ns dev.squares (:require [dev.lib.shapes :as s])) (defmethod s/area :square [x] (* (:w x) (:w x)))' >squares.bloonk
echo '(ns dev.draw (:require [dev.lib.shapes :as s] [dev.squares :as q])) (defn draw [w] (s/total [{:shape :square :w w}]))' >draw.bloonk
file=draw.bloonk
expect '(draw 3)' 0 9
expect "(defmethod s/area :dot [_] 0)" 0 "#'dev.lib.shapes/area"
said 1 'lib/shapes.bloonk: 1 tests pass, 0 fail'
"$bloonk" test lib/shapes.bloonk >out 2>&1 || { wrong=1; echo "WRONG: the tests of one program"; cat out; }
expect '[(draw 3) (s/area {:shape :dot})]' 0 '[9 0]'
echo '(ns dev.squares (:require [dev.lib.shapes :as s])) (defmethod s/area :square [x] (* 100 (:w x)))' >squares.bloonk
expect '[(draw 3) (s/area {:shape :dot})]' 0 '[300 0]'
# What a method calls can change, and then it fails in a new way.
expect '(defn same [x] x)' 0 "#'dev.draw/same"
expect '(defmethod s/area :same [x] (same x))' 0 "#'dev.lib.shapes/area"
expect '(s/area {:shape :same})' 0 '{:shape :same}'
expect '(defn same [x] (throw (ex-info "not the same" {})))' 0 "#'dev.draw/same"
expect '(s/area {:shape :same})' 1 'failed: not the same'
# A fact in another file counts too.
echo '(ns dev.squares (:require [dev.lib.shapes :as s])) (derive ::sq ::s/shape) (defmethod s/area ::s/shape [x] 7) (defmethod s/area :square [x] (* 100 (:w x)))' >squares.bloonk
expect '[(draw 3) (s/area {:shape ::q/sq}) (isa? ::q/sq ::s/shape)]' 0 '[300 7 true]'
sed -i.old 's/(derive ::sq ::s.shape)//' squares.bloonk
expect '[(draw 3) (isa? ::q/sq ::s/shape)]' 0 '[300 false]'
expect '(draw "a")' 1 'at dev.squares/dev-lib-shapes-area-for-square, squares.bloonk:1'
# A file with a mistake is repaired, and gets a new name.
cp squares.bloonk squares.good
echo '(defn f [] (nope))' >>squares.bloonk
expect '(draw 3)' 1 'unbound_name: nope'
rm squares.bloonk && mv squares.good new.bloonk
expect '(draw 3)' 0 300
file=main.bloonk

# A file that is broken by a change does not stop the REPL of another one.
echo '(ns dev.lib.tools) (defn h [x] (+ x 2))' >lib/tools.bloonk
said 1 'main.bloonk: the tests cannot run'
[ "$("$bloonk" eval lib/tools.bloonk '(h 1)' 2>&1 | head -1)" = 3 ] || { wrong=1; echo "WRONG: a broken file stops another one"; }

kill "$server"
wait "$server" || { wrong=1; echo "WRONG: the server did not end well"; }
[ ! -e .nrepl-port ] || { wrong=1; echo "WRONG: the file with the port is still there"; }
echo 1 >.nrepl-port
expect '(f 1)' 2 'the server is gone'
if [ $wrong = 0 ]; then rm -r "$folder"; echo "all good"; else echo "see $folder"; fi
exit $wrong
