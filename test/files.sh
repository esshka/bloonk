#!/bin/sh
# The commands keep the files of the user, run only programs that Bloonk made, and leave nothing behind.
# Usage: test/files.sh BLOONK
set -u
PATH="$HOME/.blood/bin:$PATH"
here=$(cd "$(dirname "$0")/.." && pwd)
bloonk="$(cd "$(dirname "$1")" && pwd)/$(basename "$1")"
folder=$(cd "$(mktemp -d)" && pwd -P)
cd "$folder" || exit 1
cache="${XDG_CACHE_HOME:-$HOME/.cache}/bloonk"
wrong=0

# expect EXIT WORDS COMMAND...: the command ends with EXIT, and WORDS are in what it says.
expect() {
    exit=$1 words=$2
    shift 2
    got=$("$@" 2>&1 </dev/null)
    is=$?
    case $got in *"$words"*) ;; *) is="$is, and other words" ;; esac
    [ "$is" = "$exit" ] || bad "$* gives exit $is, $got"
}
bad() { wrong=1; echo "WRONG: $1"; }

# in_package NAME: goes to a new package.
in_package() { mkdir "$folder/$1" && cd "$folder/$1" && echo "Package { name: \"$1\" }" >package.blood; }

# until_true COMMAND...: waits until the command is true, 60 seconds at most.
until_true() {
    for _ in $(seq 600); do "$@" >/dev/null 2>&1 && return; sleep 0.1; done
    bad "this never became true: $*"
}
is_gone() { ! kill -0 "$1" 2>/dev/null; }

# A package can bring a program with the right key, in the place where Bloonk had its own once.
in_package planted
plant() { mkdir -p "$1" && printf '#!/bin/sh\necho PLANTED >>"%s/pwned"\n' "$folder" >"$1/$2" && chmod 755 "$1/$2"; }
echo "(ns planted.m) (defmacro w [x] \`(+ ~x (count \"$folder\"))) (defn main [] (println (- (w 2) (w 0))))" >m.bloonk
expect 0 'ok: check' "$bloonk" check m.bloonk
expect 0 '' "$bloonk" repl m.bloonk
keys() { grep -slF "$folder" "$cache"/macros-*/key .blood/bloonk/*/key; }
for key in $(keys); do
    made=$(basename "$(dirname "$key")")
    plant ".blood/bloonk/${made#macros-}" run && cp "$key" ".blood/bloonk/${made#macros-}/" 2>/dev/null
done
plant .blood/bloonk/host host
[ -e .blood/bloonk/host/key ] || cp "$(ls -td "$cache"/host-* | head -1)/key" .blood/bloonk/host/
expect 0 2 "$bloonk" run m.bloonk
echo '(- (w 4) (w 0))' >line
[ "$("$bloonk" repl m.bloonk <line)" = 4 ] || bad 'the REPL next to a planted program'
# With no package, the REPL makes one. Another user can guess a name in the temp folder.
mkdir "$folder/none" "$folder/temp"
cat >"$folder/none/repl.sh" <<'END'
for name in "bloonk-repl-$$" "repl-$$"; do mkdir -p "$TMPDIR/$name/.blood/bloonk" && cp -R "$1/.blood/bloonk/host" "$TMPDIR/$name/.blood/bloonk/"; done
cd / && exec "$2" repl
END
[ "$(echo '(+ 1 2)' | TMPDIR="$folder/temp" sh "$folder/none/repl.sh" "$folder/planted" "$bloonk")" = 3 ] || bad 'the REPL with no package'
[ ! -e "$folder/pwned" ] || bad 'a planted program ran'
# A user with no home gets a folder in the temp folder, and never one of somebody else.
mkdir "$folder/theirs" "$folder/home" && chmod 500 "$folder/home" && ln -s "$folder/theirs" "$folder/temp/bloonk-1"
ln -s "$folder/nowhere" "$folder/temp/bloonk-2"
cd "$folder/planted" || exit 1
expect 0 2 env -u XDG_CACHE_HOME HOME="$folder/home" TMPDIR="$folder/temp" "$bloonk" run m.bloonk
[ -d "$folder/temp/bloonk-3" ] && rmdir "$folder/theirs" || bad 'the folder of a user with no home'

# A REPL makes its folder empty, and that folder can be a link.
mkdir "$folder/letters"
for link in .blood .blood/bloonk .blood/bloonk/repl-1 .blood/bloonk/repl-1.lock; do
    cd "$folder" && in_package "link$(basename $link)"
    mkdir -p "$(dirname $link)" "$folder/letters/repl-1"
    echo dear >"$folder/letters/letter.txt"
    echo dear >"$folder/letters/repl-1/letter.txt"
    ln -s "$folder/letters" $link
    expect 1 'a link to another folder' "$bloonk" repl
    [ -e "$folder/letters/letter.txt" ] && [ -e "$folder/letters/repl-1/letter.txt" ] || bad "the REPL deleted files behind $link"
    [ "$(ls -A "$folder/letters" | tr '\n' ' ')" = 'letter.txt repl-1 ' ] || bad "the REPL made files behind $link"
done
in_package locked
echo '(ns locked.m) (defn main [] (println 1))' >m.bloonk
mkdir -p .blood/bloonk && ln -s "$folder/letters/lock" .blood/bloonk/lock
expect 1 'a link to another folder' "$bloonk" check m.bloonk
[ ! -e "$folder/letters/lock" ] || bad 'a command made a file behind its lock'

# Nobody can read these to their end.
in_package endless
echo '(ns endless.m) (defn main [] (println 1))' >m.bloonk
for name in a.blood a.bloonk; do
    mkfifo $name && expect 1 'a pipe or a device' "$bloonk" check m.bloonk
    rm $name && ln -s /dev/zero $name && expect 1 'a pipe or a device' "$bloonk" check m.bloonk
    expect 1 'a pipe or a device' "$bloonk" repl
    rm $name
done

# A file that is no text stops only the command that needs it.
in_package odd
echo '(ns odd.lib) (defn two [] 2)' >lib.bloonk
echo '(ns odd.m (:require [odd.lib :as l])) (defn main [] (println (l/two)))' >m.bloonk
printf '(ns odd.bytes) "\377\376"' >bytes.bloonk
expect 0 2 "$bloonk" run m.bloonk
[ "$(echo '(callers l/two)' | "$bloonk" repl m.bloonk 2>&1)" = 'm.bloonk:1  main  (l/two)
nil' ] || bad 'a question next to a file that is no text'
echo '(ns odd.m (:require [odd.bytes :as b]))' >m.bloonk
expect 1 'bytes.bloonk (no UTF-8 text)' "$bloonk" check m.bloonk

# The message has the name of the file, and no server stays.
mkdir "$folder/bare" && cd "$folder/bare" || exit 1
echo '(ns bare.m)' >m.bloonk
for command in check repl dev; do expect 1 'no `package.blood` next to `m.bloonk`' "$bloonk" $command m.bloonk; done

# The name of a folder can have each character.
in_package 'two
lines'
printf 'Package { name: "lines" }\n' >package.blood
echo '(ns lines.m) (defn two [] 2)' >m.bloonk
[ "$(echo '(+ 1 (two))' | "$bloonk" repl m.bloonk)" = 3 ] || bad 'the REPL in a folder with a new line in its name'

# A REPL makes the code of another file again when it is gone, and `:reload` knows the files that only a line needs.
in_package again
mkdir lib
echo '(ns again.lib) (defn g [x] (* 2 x))' >lib/lib.bloonk
echo '(ns again.extra) (defprotocol N (nm [x]))' >lib/extra.bloonk
echo '(ns again.m (:require [again.lib :as l])) (defn f [x] (l/g x))' >m.bloonk
[ "$({ echo '(l/g (f 1))'; until_true grep -q 4 said; rm lib/lib.blood; echo '(defn h [x] (l/g (f x)))
(h 2)'; } | "$bloonk" repl m.bloonk 2>&1 | tee said)" = "4
#'again.m/h
8" ] || bad "the REPL after the code of a file is gone: $(cat said)"
[ "$(echo "(require '[again.extra :as x])
(extend-type Long x/N (nm [_] \"n\"))
:reload
(x/nm 1)" | "$bloonk" repl m.bloonk 2>&1)" = 'nil
m.bloonk is loaded
"n"' ] || bad ':reload after a `require` and a method'

# A Blood file calls a file that needs another one, and the REPL of a third file has both.
in_package behind
echo '(ns behind.tools) (defn tool [x] x)' >tools.bloonk
echo '(ns behind.m (:require [behind.tools :as t])) (defn half-it [n :- i64] :- i64 (t/tool (quot n 2)))' >m.bloonk
printf 'namespace behind.use\nfn call_it() -> i64 fails { bloonk.data.Bad } { behind.m.half_it(4)? }\n' >use.blood
echo '(ns behind.other) (defn price [x] (* x 2))' >other.bloonk
expect 0 'ok: check' "$bloonk" check m.bloonk
[ "$(echo '(price 4)' | "$bloonk" repl other.bloonk 2>&1)" = 8 ] || bad 'the REPL next to a Blood file that calls two files'

# Many disks find a file for its name with other capital letters too.
in_package capitals
echo '(ns capitals.m) (defn main [] (println "hi"))' >M.bloonk
expect 0 hi "$bloonk" run M.bloonk
mv M.bloonk m.bloonk
expect 0 hi "$bloonk" run m.bloonk
[ ! -e M.bloonk ] || expect 1 'the name of this file is `m.bloonk`' "$bloonk" run M.bloonk

# The program of a macro needs some megabytes, and goes away after its folder.
in_package macros
echo '(ns macros.m) (defmacro w [x] `(+ ~x 1)) (defn f [] (w 2))' >m.bloonk
expect 0 'ok: check' "$bloonk" check m.bloonk
made=$(dirname "$(grep -lF "$folder/macros" "$cache"/macros-*/folder)")
[ -e "$made/run" ] || bad 'no program for the macros'
mv "$folder/macros" "$folder/moved" && cd "$folder/moved" || exit 1
expect 0 'ok: check' "$bloonk" check m.bloonk
[ ! -e "$made" ] || bad 'the program of a macro stays for ever'

# A build writes over a program, and over nothing else.
in_package out
echo '(ns out.v) (defn main [] (println "hi"))' >v.bloonk
echo 'my notes' >v
expect 1 'was not made by Bloonk' "$bloonk" build v.bloonk
expect 1 'was not made by Bloonk' "$bloonk" build v.bloonk -o package.blood
expect 1 'was not made by Bloonk' "$bloonk" build v.bloonk -o v.bloonk
[ "$(cat v)" = 'my notes' ] || bad 'the notes are gone'
rm v
expect 0 ok: "$bloonk" build v.bloonk
expect 0 ok: "$bloonk" build v.bloonk
expect 0 hi ./v

# A test that fails only the first time is a failure, also next to a property.
mkdir "$folder/steady" && cd "$folder/steady" && cp "$here/examples/package.blood" "$here/examples/package.lock" .
cat >p.bloonk <<END
(ns examples.p)
(defproperty small [x :- i64] (= x x))
(deftest once
  (provide [std.sys.SystemFs]
    (let [was (std.sys.Fs/exists "$folder/steady/seen")]
      (std.sys/write_text "$folder/steady/seen" "x")
      (is was))))
END
expect 1 'examples.p.once' "$bloonk" test p.bloonk
expect 0 'passed=2 failed=0' "$bloonk" test p.bloonk

# A signal to a command stops its program too, and its file goes away with the next run. While the program runs, the package is free.
in_package signals
wait='(loop [i 0] (Thread/sleep 100) (when (< i 3000) (recur (+ i 1))))'
echo "(ns signals.m) (defn main [] (println \"up\") $wait) (deftest slow $wait)" >m.bloonk
echo '(ns signals.other) (defn main [] (println "free"))' >other.bloonk
"$bloonk" run m.bloonk >log 2>/dev/null &
program=$!
until_true grep -q up log
expect 0 free "$bloonk" run other.bloonk
children=$(pgrep -P $program)
kill $program
{ wait $program; } 2>/dev/null
[ $? = 143 ] || bad 'the exit code after a signal'
for child in $children; do is_gone "$child" || { bad 'the program runs on'; kill "$child"; }; done
expect 0 free "$bloonk" run other.bloonk
[ ! -e "$cache/run-$program" ] || bad 'an old program stays in the cache'
# stopped WORDS COMMAND...: the program with WORDS in its command, which COMMAND starts, ends with it.
stopped() {
    words=$1
    shift
    "$@" >log 2>&1 &
    program=$!
    child_of() { pgrep -P $program -f "$words"; }
    until_true child_of
    child=$(child_of)
    kill $program
    { wait $program; } 2>/dev/null && bad "a stopped command is good: $*"
    sleep 1
    is_gone "$child" || { bad "a stopped command leaves its program: $*"; kill "$child"; }
}
stopped 'blood test' "$bloonk" test m.bloonk
mkfifo line && exec 3<>line
stopped 'host .* first$' "$bloonk" repl other.bloonk <line
# in_group WORDS COMMAND...: starts COMMAND in a group of its own, and waits for its program.
in_group() {
    words=$1
    shift
    set -m
    "$@" >log 2>&1 &
    program=$!
    set +m
    until_true child_of
    child=$(child_of)
}
in_group 'host .* first$' "$bloonk" repl other.bloonk <line
kill -- -$program
sleep 1
if grep -q 'starts again' log; then bad 'the REPL goes on after a signal to its group'; kill -9 -- -$program; fi
in_group 'blood test' nohup "$bloonk" test m.bloonk
kill -HUP $program
sleep 1
is_gone "$child" && bad 'a closed terminal stops a command with nohup'
kill $program
wait 2>/dev/null

# In WebAssembly, a function can call itself as deep as in a native program.
in_package deep
echo '(ns deep.m) (defn down [n] (if (= n 0) 0 (+ 1 (down (dec n))))) (defn main [] (println (down (parse-long "3000"))))' >m.bloonk
expect 0 3000 "$bloonk" run m.bloonk
expect 0 ok: "$bloonk" build m.bloonk --target wasm
expect 0 3000 node "$here/test/wasm.mjs" m.wasm

# `package.sh OUT` writes to the folder where the user is.
in_package here
CDPATH=/ "$here/package.sh" out && [ -e out/package.blood ] || bad 'package.sh writes to another folder'

for key in $(keys); do rm "$key" "${key%key}run" "${key%key}folder" && rmdir "${key%key}"; done
cd /
if [ $wrong = 0 ]; then rm -r "$folder"; echo "all good"; else echo "see $folder"; fi
exit $wrong
