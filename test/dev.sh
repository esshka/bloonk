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

# The port of somebody else does not count: from a folder above, a link, a pipe with no end.
echo 1 >../.nrepl-port
expect '(f 1)' 2 'no server runs here'
ln -s /dev/zero .nrepl-port
expect '(f 1)' 2 'no server runs here'
rm .nrepl-port
mkfifo .nrepl-port
expect '(f 1)' 2 'no server runs here'
rm .nrepl-port ../.nrepl-port
"$bloonk" dev main.bloonk >log 2>&1 &
server=$!
said 1 'main.bloonk is loaded'
expect '(f 1)' 0 3
# A second server would take the port file of the first one.
if got=$("$bloonk" nrepl 2>&1) || [ "${got#bloonk: a server runs here already, on port "$(cat .nrepl-port)"}" = "$got" ]; then wrong=1; echo "WRONG: a second server: $got"; fi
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

# The program dies between two lines. The next line gets its own answer, and so do the ones after it.
repl=$(pgrep -P "$server" -f -- --serve)
kill -9 "$(pgrep -P "$repl")"
expect '(f 1)' 0 'The program stopped, so it starts again. Your functions and values are still here.
4'
expect '(f 2)' 0 7
kill -9 "$(pgrep -P "$repl")"
sleep 2
expect '(f 3)' 0 10
expect 'kept' 0 21

# A file with a new name has new code.
mv lib/tools.bloonk lib/new.bloonk
echo '(ns dev.lib.tools) (defn g2 [x] (+ x 1))' >lib/new.bloonk
expect '(f 1)' 1 'unbound_name: dev.lib.tools.g'
rm lib/new.bloonk
echo '(ns dev.lib.tools) (defn g [x] (+ x 1))' >lib/tools.bloonk
expect '(f 1)' 0 4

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
# A pager that waits stops nobody else, and the time limit counts for it too.
mkfifo pager
sleep 60 <pager &
pager=$!
"$bloonk" eval main.bloonk '(dotimes [i 100000] (println "a line that is a bit longer than the other ones" i))' --timeout 8 >pager 2>/dev/null &
slow=$!
expect '[(f 1) kept]' 0 '[6 21]' --timeout 30
wait "$slow"
[ $? = 3 ] || { wrong=1; echo "WRONG: a pager stops the time limit"; }
kill "$pager"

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
# Versions of a function on live data. Only the code of the file asks the world outside, and only once.
cat >draft.bloonk <<'END2'
(ns dev.draft)
; The price ) of one.
(defn price
  "Cents."
  [item]
  (/ (:total item) (:count item))) ; after
(defn logged [path :- str item] {:needs [std.sys.Fs] :fails [std.sys.IoError std.Malformed]}
  (let [old (? (std.sys.Fs/read_text path))]
    (? (std.sys.Fs/write_atomic path (str old "x")))
    [(count old) (price item)]))
(defn bill [n :- i64] :- i64 (+ 1 (rate n)))
(defn rate [n :- i64] :- i64 (* n 2))
(defn lone [] 1)
END2
file=draft.bloonk
printf x >log.txt
expect '(drafts)' 0 'no drafts'
expect '(draft price [item] (let [n (:count item)] (if (= n 0) 0 (/ (:total item) n)))) (draft price [item] (:total item))' 0 'draft 1 of price
draft 2 of price'
expect '(draft price [item] (nope item))' 1 'unbound_name: nope'
expect '(draft nope [item] 1)' 1 'there is no `(defn nope ..)`'
expect '(compare-drafts (logged "log.txt" {:total 6 :count 2}))' 0 'file  [1 3]
1     [1 3]
2     [1 6]'
[ "$(cat log.txt)" = xx ] || { wrong=1; echo "WRONG: a draft wrote a file"; }
expect '(compare-drafts (logged "log.txt" {:total 6 :count 0}))' 0 'file  failed: a number cannot be divided by zero, at price, draft.bloonk:6
1     [2 0]
2     [2 6]'
[ "$(cat log.txt)" = xxx ] || { wrong=1; echo "WRONG: a draft wrote a file after a failure"; }
expect '(at price item)' 0 '{:total 6, :count 0}'
expect '(draft price [item] 7) (compare-drafts)' 0 '3     [2 7]'
expect '(compare-drafts (+ 1 2))' 1 'this code uses no function that has a draft'
# A failure that stops the program.
expect '(draft rate [n :- i64] :- i64 1) (compare-drafts (bill 9223372036854775807))' 1 'file  failed: the result is too big for a whole number, at rate, draft.bloonk:12
1     2'
expect '(draft rate [n :- i64] :- str "a")' 1 'type_mismatch'
# The file gets a draft, and all around it stays. Then the program goes on with it.
expect '(compare-drafts (price {:total 1 :count 0}))' 0 '1     0'
chmod 444 $file
expect '(keep-draft price 1)' 1 '`draft.bloonk` is read-only'
chmod 664 $file
sed 's/^(defn price/; more\
(defn price/' $file >new && cat new >$file
sed 's/^  (\/ (:total item) (:count item)))/(let [n (:count item)] (if (= n 0) 0 (\/ (:total item) n))))/' $file | perl -0pe 's/\[item\]\n/[item] /' >want
expect '(keep-draft price 1)' 0 'draft 1 of price is in draft.bloonk'
cmp want $file || { wrong=1; echo "WRONG: the text around a draft"; diff want $file; }
[ "$(ls -l $file | cut -c1-10)" = -rw-rw-r-- ] || { wrong=1; echo "WRONG: the rights of the file"; }
expect '(go-on)' 0 "\`price\` starts again
0"
expect '(keep-draft price 2)' 1 '`price` has no draft 2'
# It does not go over a change, and not into code that Blood refuses then.
sed 's/(\* n 2)/(* n 3)/' $file >new && cat new >$file
cp $file want
expect '(keep-draft rate 1)' 1 'is not the one from before this draft any more'
expect '(drop-drafts rate) (draft lone [a] a)' 0 'draft 1 of lone'
echo '(defn calls-lone [] (lone))' | tee -a want >>$file
expect '(keep-draft lone 1)' 1 'with this draft the code is refused, so `draft.bloonk` stays as it is'
cmp want $file || { wrong=1; echo "WRONG: a refused draft is in the file"; }
expect '(calls-lone)' 0 1
expect '(defn drafts [] "mine") (drafts)' 0 '"mine"'
file=main.bloonk

# The tests run after a change of the code that they need. The next answer has the news, once.
expect '(run-tests)' 0 '{:pass 1, :fail 0}'
expect '(+ 1 2)' 0 3 # The other file has a REPL of its own now.
"$bloonk" eval lib/tools.bloonk '(g 1)' >out 2>&1
echo '(ns dev.lib.tools) (defn g [x] (+ x 3))' >lib/tools.bloonk
said 1 'main.bloonk: 0 tests pass, 1 fail'
# Nobody hears this answer, so the next one has the news.
expect '(loop [i 0] (if (= i 2) i (recur (if (= i 1) 0 1))))' 3 'stopped after 1 seconds' --timeout 1
expect '(t/g 1)' 0 '4
bloonk: after the last change, a test fails in `main.bloonk`: halves.'
[ "$("$bloonk" eval main.bloonk '(t/g 1)' 2>&1)" = 4 ] || { wrong=1; echo "WRONG: old news"; }
expect '(run-tests)' 1 'FAILED halves, main.bloonk:6
4 != 3
{:pass 0, :fail 1}'
passes=$(grep -cF 'main.bloonk: 1 tests pass, 0 fail' log)
echo '(ns dev.lib.tools) (defn g [x] (+ x 2))' >lib/tools.bloonk
said $((passes + 1)) 'main.bloonk: 1 tests pass, 0 fail'
expect '(t/g 1)' 0 'bloonk: the tests of `main.bloonk` pass again'
# A question does not wait for tests that need a long time.
echo '(ns dev.slow) (deftest slow (std.tasks.sleep (std.time.millis 20000)) (is (= 1 1)))' >slow.bloonk
for _ in $(seq 200); do [ -e slow.blood ] && break; sleep 0.1; done
[ "$("$bloonk" eval main.bloonk '(t/g 1)' --timeout 12 2>&1)" = 3 ] || { wrong=1; echo "WRONG: a question waits for tests"; }
rm slow.bloonk

# A method in another file. The tests of the file with the `defmulti` run without it, and the REPL keeps it.
echo '(ns dev.lib.shapes) (defmulti area :shape) (defn total [xs] (reduce + (map area xs))) (deftest alone (is (thrown? Exception (area {:shape :square}))))' >lib/shapes.bloonk
echo '(ns dev.squares (:require [dev.lib.shapes :as s])) (defmethod s/area :square [x] (* (:w x) (:w x)))' >squares.bloonk
echo '(ns dev.draw (:require [dev.lib.shapes :as s] [dev.squares :as q])) (defn draw [w] (s/total [{:shape :square :w w}]))' >draw.bloonk
file=draw.bloonk
# The first question to a file compiles all of it, next to the other checks.
expect '(draw 3)' 0 9 --timeout 600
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
if grep -q nope squares.blood; then wrong=1; echo "WRONG: a mistake stays in the Blood file"; fi
rm squares.bloonk && mv squares.good new.bloonk
expect '(draw 3)' 0 300
file=main.bloonk

# A file that is broken by a change does not stop the REPL of another one.
echo '(ns dev.lib.tools) (defn h [x] (+ x 2))' >lib/tools.bloonk
said 1 'main.bloonk: the tests cannot run'
[ "$("$bloonk" eval lib/tools.bloonk '(h 1)' 2>&1 | head -1)" = 3 ] || { wrong=1; echo "WRONG: a broken file stops another one"; }

# What you send hides the code of the file, until you save the file again. That counts for methods too.
cat >types.bloonk <<'END'
(ns dev.types (:require [dev.lib.shapes :as s]))
(defprotocol P (area [x]) (size [x]))
(defprotocol Q (name-of [x]))
(defrecord R [a] P (area [_] 1) (size [_] 1))
(defmethod s/area ::x [_] 1)
END
file=types.bloonk
expect '(extend-type R Q (name-of [_] "R") dev.types/P (area [_] 1) (size [_] 1))' 0 nil
expect '(defmethod s/area :dev.types/x [_] 1)' 0 "#'dev.lib.shapes/area"
expect '(extend-type String P (area [_] 7) (size [_] 7))' 0 nil
expect '(def w (reify P (area [_] 5) (size [_] 6)))' 0 "#'dev.types/w"
sed 's/\[_\] 1)/[_] 2)/g' $file >new && mv new $file
expect '[(size (->R 1)) (name-of (->R 1)) (s/area {:shape ::x}) (area "a")]' 0 '[2 "R" 2 7]'
# A method, a record and a protocol can go away, and the values stay.
sed 's/(size /(big /g' $file >new && mv new $file
expect '[(area w) (big (->R 1)) (area "a")]' 0 '[5 2 7]'
expect '(extend-type String P (size [_] 7))' 1 'has no method `size`'
sed '/defrecord/d; /defprotocol Q/d' $file >new && mv new $file
expect '(area w)' 0 5
# The place is in the file, and not in the line.
echo '(ns dev.lib.gone) (defn g [x] x)' >lib/gone.bloonk
echo '(ns dev.types (:require [dev.lib.gone :as g]))' >$file
expect '(g/g 1)' 0 1
rm lib/gone.bloonk
expect '(g/g 1)' 1 '--> types.bloonk:1:26'
echo '(ns dev.types)' >$file
expect "(require '[dev.lib.shapes :as s])" 0 nil
printf '(ns dev.types (:require [dev.lib.tools :as s]))\n(defn k [x] x)\n' >$file
expect '(k 1)' 1 '--> an earlier line:'
: >$file
expect '(k 1)' 1 '--> types.bloonk:1:1'
mv main.bloonk main.old
said 1 'bloonk: `main.bloonk` is not there any more'
mv main.old main.bloonk
file=main.bloonk

kill "$server"
wait "$server" || { wrong=1; echo "WRONG: the server did not end well"; }
[ ! -e .nrepl-port ] || { wrong=1; echo "WRONG: the file with the port is still there"; }

# A package with Blood files.
mkdir -p mixed/lib && cd mixed || exit 1
echo 'Package { name: "mix" }' >package.blood
echo '(ns mix.lib.tools (:require [mix.util :as u])) (defn g [x] (+ x 1)) (defn size [n :- i64] (count (u/names n)))' >lib/tools.bloonk
echo '(ns mix.books) (defn paid [n :- i64] :- i64 (* n 2))' >books.bloonk
echo 'namespace mix.util
pub fn names(n: i64) -> Vec<str> { ["a", "b", "c"] }' >util.blood
echo 'namespace mix.rate
pub fn rate(n: i64) -> i64 { mix.books.paid(n) }' >rate.blood
cat >main.bloonk <<'END'
(ns mix.main (:require [mix.lib.tools :as t] [mix.rate :as r]))
(defn f [x] (t/g (* x 2)))
(defn size [n :- i64] (t/size n))
(defn rate [n :- i64] (r/rate n))
(defn price [n :- i64] {:needs [std.tasks.Tasks]} (reduce + 0 (pmap (fn [x :- i64] (r/rate x)) [n n])))
(defn pay [n :- i64] {:needs [std.tasks.Tasks]} (let [p (price n)] (nth [1] p)))
(defn start [n :- i64] :- i64 n)
(defn owe [n :- i64] (let [p (r/rate n)] (nth [2] p)))
END
# A Blood file can start the program.
echo 'namespace mix.start
pub fn start(n: i64) -> i64 { mix.main.start(n) }' >start.blood
"$bloonk" check books.bloonk >/dev/null 2>&1
"$bloonk" dev main.bloonk >log 2>&1 &
server=$!
said 1 'main.bloonk is loaded'
expect '[(f 1) (size 1) (rate 1)]' 0 '[3 3 2]'

# A second save while the server compiles the first one.
for gap in 0.3 0.7 1.1; do
    sed 's/(+ x [0-9]*)/(+ x 1000)/' lib/tools.bloonk >new && cat new >lib/tools.bloonk
    sleep $gap
    sed 's/(+ x [0-9]*)/(+ x 2000)/' lib/tools.bloonk >new && cat new >lib/tools.bloonk
    sleep 4
    expect '(f 1)' 0 2002
    expect '(let [a 1] (f a))' 0 2002
    expect '(f 1)' 0 2002
done
# A tool can set the time of a file back.
cp -p lib/tools.bloonk old
sed 's/(+ x 2000)/(+ x 3000)/' lib/tools.bloonk >new && cat new >lib/tools.bloonk
touch -r old lib/tools.bloonk
expect '(f 1)' 0 3002

# A Bloonk file that only a Blood file calls. An answer from before the change does not count.
expect '(pay 5)' 1 'there is no place 20'
sed 's/(\* n 2)/(* n 20)/' books.bloonk >new && cat new >books.bloonk
sed 's/(nth \[1\] p)/[:pay p]/' main.bloonk >new && cat new >main.bloonk
expect '(go-on)' 1 '(price 5) needs more than plain data, and the program waits there'
expect '(rate 1)' 0 20
expect '(go-on (price 5))' 1 'code in a call that waits cannot do that'
expect '(go-on 200)' 0 '[:pay 200]'
# `start.blood` calls the file that changes, but `rate.blood` does not, so its answer still counts.
expect '(owe 5)' 1 'there is no place 100'
sed 's/(nth \[2\] p)/[:owe p]/' main.bloonk >new && cat new >main.bloonk
expect '(go-on)' 0 '[:owe 100]'

# The code of `size` depends on the type that the Blood function gives.
echo 'namespace mix.util
pub fn names(n: i64) -> str { "éé" }' >util.blood
expect '(size 1)' 0 2

# A Bloonk file with another name.
mv lib/tools.bloonk lib/things.bloonk
mv lib/tools.blood lib/things.blood
expect '(f 1)' 0 3002
expect '(let [a 1] (f a))' 0 3002

# A Blood file with another name, and one that is gone.
mv rate.blood cost.blood
expect '(rate 1)' 0 20
expect '(+ 1 1)' 0 2
mv cost.blood cost.txt
expect '(rate 1)' 1 'unbound_name: mix.rate.rate'
mv cost.txt rate.blood
expect '(rate 2)' 0 40

# A message with no session does not stop the load of the server itself.
sleep 3
loads=$(grep -cF 'main.bloonk is loaded' log)
echo '; more' >>main.bloonk
for _ in 1 2 3 4 5 6 7 8; do
    printf 'd2:op9:interrupted2:op5:closee' | nc -w 1 127.0.0.1 "$(cat .nrepl-port)" >/dev/null
    sleep 0.1
done
said $((loads + 1)) 'main.bloonk is loaded'

kill "$server"
wait "$server" || { wrong=1; echo "WRONG: the server did not end well"; }

# A file whose types have methods for another file gets a new name for its `ns`, and then a line that is refused.
mkdir ../live && cd ../live || exit 1
echo 'Package { name: "live" }' >package.blood
echo '(ns live.shapes) (defmulti area :k) (defprotocol P (p [x]))' >shapes.bloonk
echo '(ns live.main (:require [live.shapes :as s])) (defmethod s/area :sq [x] (* (:w x) (:w x))) (defrecord R [a] s/P (p [_] a)) (defn f [w] [(s/area {:k :sq :w w}) (s/p (->R 3))])' >main.bloonk
"$bloonk" dev main.bloonk >log 2>&1 &
server=$!
said 1 'main.bloonk is loaded'
expect '(f 3)' 0 '[9 3]'
sed 's/live.main/live.start/' main.bloonk >new && cat new >main.bloonk
expect '(f 4)' 0 '[16 3]'
expect '(ns live.start)' 1 'there is no `(defprotocol P ..)`'
expect '(let [a 5] (f a))' 0 '[25 3]'

# Somebody kills the REPL, and its program goes on until it stops. The first answer that somebody hears says that the values are gone.
expect '(def kept 1)' 0 "#'live.start/kept"
kill -9 "$(pgrep -P "$server" -f -- --serve)"
expect 'kept' 0 1
expect '(loop [i 0] (if (= i 2) i (recur (if (= i 1) 0 1))))' 3 'stopped after 10 seconds' --timeout 10
expect '(f 3)' 0 'the REPL of `main.bloonk` ended'
[ "$("$bloonk" eval main.bloonk '(f 3)' 2>&1)" = '[9 3]' ] || { wrong=1; echo "WRONG: the end of the REPL is told again"; }

# The server ends at once, also while tests run, and stops them.
echo '(deftest spin (is (= 1 (loop [i 0] (if (= i 2) i (recur (if (= i 1) 0 1)))))))' >>main.bloonk
for _ in $(seq 200); do tests=$(pgrep -P "$server" -f ' test main.bloonk') && break; sleep 0.1; done
sleep 2
before=$(date +%s)
kill "$server"
wait "$server" || { wrong=1; echo "WRONG: the server did not end well"; }
[ $(($(date +%s) - before)) -lt 10 ] || { wrong=1; echo "WRONG: the server waits for its tests"; }
if [ -z "$tests" ] || kill -0 "$tests" 2>/dev/null; then wrong=1; echo "WRONG: the tests did not start, or they still run"; fi
cd .. || exit 1
echo 1 >.nrepl-port
expect '(f 1)' 2 'the server is gone'
if [ $wrong = 0 ]; then rm -r "$folder"; echo "all good"; else echo "see $folder"; fi
exit $wrong
