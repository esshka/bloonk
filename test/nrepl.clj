;; An editor must get the same answers from `bloonk nrepl` and from the real nREPL server of Clojure.
;; After that come the things that only Bloonk has: files, places in files, and crashes.
;; Usage: clojure -J-Djdk.attach.allowAttachSelf -Sdeps '{:deps {nrepl/nrepl {:mvn/version "1.3.1"}}}' -M test/nrepl.clj BLOONK
(require '[clojure.java.io :as io]
         '[clojure.java.shell :refer [sh]]
         '[clojure.set :as set]
         '[clojure.string :as str]
         '[nrepl.core :as nrepl]
         '[nrepl.server :as server])

(def bloonk (.getAbsolutePath (io/file (first *command-line-args*))))
(def folder (.toFile (java.nio.file.Files/createTempDirectory "bloonk-nrepl" (make-array java.nio.file.attribute.FileAttribute 0))))
(def problems (atom 0))

(defn check [what want got]
  (when (not= want got)
    (swap! problems inc)
    (println "WRONG:" what "\n  want:" (pr-str want) "\n  got: " (pr-str got))))

(defn copy-tree [from to]
  (doseq [f (file-seq (io/file from)) :when (.isFile f)]
    (let [out (io/file to (str (.relativize (.toPath (io/file from)) (.toPath f))))]
      (io/make-parents out)
      (io/copy f out))))

(defn ask
  "All that a server says to one message, in a form that does not depend on time."
  [client message]
  (let [id (:id message (str (random-uuid)))
        ;; Another thread can read the answer before this one looks, so take the place in the stream before the question.
        seen (client)
        _ (client (assoc message :id id))
        [start end] (split-with #(not (some #{"done"} (:status %))) (filter #(= id (:id %)) seen))
        all (vec (concat start (take 1 end)))
        text (fn [k] (apply str (keep k all)))]
    {:values (vec (keep :value all))
     :out (text :out)
     :err (text :err)
     :status (into (sorted-set) (mapcat :status) all)
     :ns (last (keep :ns all))
     :new-session (some :new-session all)
     :all all}))

;; Blood refuses a loop with no way out.
(def endless "(loop [i 0] (if (= i 2) i (recur (if (= i 1) 0 1))))")

(defn talk
  "What one server says to an editor from start to end."
  [client]
  (let [out (atom [])
        note (fn [what answer] (swap! out conj [what (if (contains? answer :all) (-> (dissoc answer :all :new-session) (update :err (complement empty?))) answer)]))
        session (:new-session (ask client {:op "clone"}))
        run (fn [code & more] (let [a (ask client (into {:op "eval" :session session :code code} (map vec (partition 2 more))))] (note code a) a))]
    (doseq [code ["(+ 1 2)" "(println \"é\") :a (println 2) \"b\"" "(def x 5)" "(+ x 1)" "(defn f [a] (* a x)) (f 2)" "(f 3)" "(def x 6) (f 3)"
                  "(let [a 1] (+ a x))" "(throw (ex-info \"no\" {:a 1}))" "(do (println 1) (throw (ex-info \"no\" {})))" "(+ 1" "(nope 1)" "" ";; nothing" "nil"]]
      (run code))
    (run "(+ x 1)" :ns "user")
    (note "no session" (ask client {:op "eval" :code "(+ 1 2)"}))
    (note "no code" (ask client {:op "eval" :session session}))
    (note "no such op" (ask client {:op "nope" :session session}))
    (note "no such session" (ask client {:op "eval" :session "nope" :code "1"}))
    (note "nothing to stop" (ask client {:op "interrupt" :session session}))
    (doseq [id ["busy" nil]]
      (let [answer (future (ask client {:op "eval" :session session :id "busy" :code endless}))]
        (Thread/sleep 1500)
        (note "stop another one" (ask client {:op "interrupt" :session session :interrupt-id "nope"}))
        (note "stop" (ask client (cond-> {:op "interrupt" :session session} id (assoc :interrupt-id id))))
        (note "a line that is stopped" (assoc @answer :err ""))
        (run "[x (f 1)]")))
    ;; Names. Clojure has more of them, and other texts.
    (run "(defn six \"Six.\" ([] 6) ([a & more] a))")
    (run "(defmacro mac [x] x)")
    ;; Bloonk gives another value for this one.
    (ask client {:op "eval" :session session :code "(defrecord User [name age])"})
    (run "(require '[clojure.string :as str])")
    (run "(require '[clojure.set :as set :refer [map-invert]] '[clojure.test :refer [testing]])")
    (run "(set/union #{1} (set (keys (map-invert {:a 2}))))")
    (let [ours #(sort-by :candidate (filter (fn [c] (or (= "user" (:ns c)) (#{"map" "map-indexed" "if" "if-let" "str/join" "clojure.string/join" "set/union" "clojure.set/union" "map-invert" "testing" "'map"} (:candidate c)))) (:completions (last (:all %)))))
          more {:extra-metadata ["arglists" "doc"]}]
      (doseq [part ["si" "ma" "m-i" "if" "str/jo" "clojure.string/jo" "set/un" "clojure.set/un" "map-inv" "testi" "->U" "zzz" "nope/x" "'ma" "'si"]]
        (note (str "names from " part) {:names (ours (ask client {:op "completions" :session session :ns "user" :prefix part}))}))
      ;; Which names a short part finds. Clojure has more of them.
      (let [known (set (map second (re-seq #"(?m)^\{:name (\S+) (?!:ns|:kind class)" (slurp "core/docs.clj"))))]
        (doseq [part ["mi" "ne" "ifn" "ls" "m-" "ma" "s-b" "so" "wn" "not-" "e" "c-" "->" "bs" "kv"]]
          (note (str "all names from " part) {:names (sort (filter known (map :candidate (:completions (last (:all (ask client {:op "completions" :session session :ns "user" :prefix part})))))))})))
      (run "(defn tags [] [::mine-one :user/mine-two ::set/mine-three])")
      (doseq [part ["::mi" "::set/mi" ":user/mi" ":clojure.set/mi" "::nope/mi" "::se"]]
        (note (str "keywords from " part) {:names (filter #(or (str/includes? (:candidate %) "mine") (= "::set" (:candidate %))) (:completions (last (:all (ask client {:op "completions" :session session :ns "user" :prefix part})))))}))
      (note "names with more" {:names (filter #(= "user" (:ns %)) (:completions (last (:all (ask client {:op "completions" :session session :ns "user" :prefix "si" :options more})))))})
      (note "no prefix" {:status (disj (:status (ask client {:op "completions" :session session})) "namespace-not-found")})
      (doseq [sym ["six" "mac" "map" "str/join" "set/union" "map-invert" "clojure.set/join" "testing" "set/union'" "set/nope" "when" "if" "->User" "user/six" "nope" "no.such/x"]]
        (let [{:keys [info status]} (last (:all (ask client {:op "lookup" :session session :ns "user" :sym sym})))]
          (note (str "lookup " sym) {:status status :info (if (map? info) (merge (select-keys info [:ns :name :macro :special-form]) (when (= "user" (:ns info)) (select-keys info [:arglists :arglists-str]))) info)})))
      (doseq [m [{} {:sym ""}]] (note "lookup of nothing" (update (ask client (into {:op "lookup" :session session} m)) :status disj "namespace-not-found"))))
    (check "a session is in the list" true (boolean (some #{session} (:sessions (first (:all (ask client {:op "ls-sessions"})))))))
    (note "close" (ask client {:op "close" :session session}))
    (note "after the end" (ask client {:op "eval" :session session :code "1"}))
    @out))

(copy-tree "test/repl" folder)
(def process (-> (ProcessBuilder. [bloonk "nrepl"]) (.directory folder) (.redirectErrorStream true) .start))
(def first-line (.readLine (io/reader (.getInputStream process))))
(def port (parse-long (slurp (io/file folder ".nrepl-port"))))
(check "the first line" (str "nREPL server started on port " port " on host localhost - nrepl://localhost:" port) first-line)

(def connection (nrepl/connect :port port))
(def client (nrepl/client connection 100000))
(def real (server/start-server))

(let [mine (future (talk client))
      want (with-open [c (nrepl/connect :port (:port real))] (talk (nrepl/client c 100000)))]
  (check "the number of answers" (count want) (count @mine))
  (doseq [[[what w] [_ g]] (map vector want @mine)] (check what w g)))

;; Files. The editor has a change in this one that is not saved.
(def main (.getAbsolutePath (io/file folder "main.bloonk")))
(def tools (.getAbsolutePath (io/file folder "lib/tools.bloonk")))
(def session (:new-session (ask client {:op "clone"})))
(defn in [code & more] (ask client (into {:op "eval" :session session :code code} (map vec (partition 2 more)))))
(def changed (str (slurp main) "\n(defn only-in-the-editor [] 77)\n"))

(let [a (ask client {:op "load-file" :session session :file changed :file-path main :file-name "main.bloonk"})]
  (check "a file" [["nil"] #{"done"} "app.main"] ((juxt :values :status :ns) a)))
(check "a function that is not saved" ["77"] (:values (in "(only-in-the-editor)" :ns "app.main")))
(let [{:keys [err status]} (in "(nope 1)" :ns "app.main" :file main :line 12 :column 5)]
  (check "the place of a mistake" true (str/includes? err "main.bloonk:12:5"))
  (check "the status of a mistake" #{"eval-error" "done"} status))
(check "the namespace stays" ["(def x 1)" ["#'app.main/x"]] ["(def x 1)" (:values (in "(def x 1)"))])
(check "each file has its own values" [["#'app.lib.tools/x"] "app.lib.tools"] ((juxt :values :ns) (in "(def x 2)" :file tools :line 1 :column 1 :ns "app.lib.tools")))
(check "back to the first file" [["1"] "app.main"] ((juxt :values :ns) (in "x" :ns "app.main")))
(let [a (in "(crash 5)" :ns "app.main")]
  (check "a crash" [[] #{"eval-error" "done"}] ((juxt :values :status) a))
  (check "a crash says why" true (str/includes? (:err a) "integer_overflow")))
(check "after a crash" ["[1 77]"] (:values (in "[x (only-in-the-editor)]" :ns "app.main")))
(check "the ns of the file again" ["nil"] (:values (in (first (str/split changed #"\n\n")) :ns "user")))
(check "in-ns" [["nil"] "app.lib.tools"] ((juxt :values :ns) (in "(in-ns 'app.lib.tools)")))
(check "after in-ns" ["2"] (:values (in "x")))
(check "*ns*" ["app.lib.tools"] (:values (in "*ns*")))
(check "a namespace with no file" #{"eval-error" "done"} (:status (in "1" :ns "no.such.file")))
(check "a file with a mistake" #{"eval-error" "done"} (:status (ask client {:op "load-file" :session session :file (str changed "(defn") :file-path main})))
(check "after a file with a mistake" ["77"] (:values (in "(only-in-the-editor)" :ns "app.main")))
(check "a value of another file after a change there" ["8"]
       (do (spit tools (str (slurp tools) "\n(defn eight [] 8)\n")) (:values (in "(t/eight)" :ns "app.main"))))

;; Names, for a file that has a mistake now. No editor and no code can make these wait.
(def broken (str/replace changed "(* 2 (six))" "(* 2 (six"))
(ask client {:op "load-file" :session session :file (str broken "\n(defn only-here [a b] (+ a (tr") :file-path main})
(defn ask-last [message] (last (:all (ask client message))))
(defn about [op & more] (dissoc (ask-last (into {:op op :session session :ns "app.main"} (map vec (partition 2 more)))) :id :session))
(defn offered [& more] (map :candidate (:completions (apply about "completions" more))))
(defn url [path] (str "file:" (str/replace path " " "%20")))
(def real-main (.getCanonicalPath (io/file main)))
(check "a function in a file with a mistake" ["only-here" "only-in-the-editor"] (offered :prefix "only"))
(check "a name behind an alias" ["t/triple"] (offered :prefix "t/tr"))
(check "locals" {:candidate "limit" :type "local"} (first (:completions (about "complete" :symbol "li" :context "(defn total [items limit] (map __prefix__"))))
(check "a place" {:file (url real-main) :line 9 :column 1 :name "six" :ns "app.main" :arglists-str "[]" :status ["done"]} (about "info" :symbol "six"))
(check "a place in another file" [(url (.getCanonicalPath (io/file tools))) 4] ((juxt :file :line) (about "info" :sym "t/triple")))
(check "a namespace" [(url (.getCanonicalPath (io/file tools))) 1] ((juxt :file :line) (:info (about "lookup" :sym "t"))))
;; A folder that nobody can read takes away only its own names.
(def closed (io/file folder "closed"))
(.mkdir closed)
(.setExecutable closed false false)
(.setReadable closed false false)
(check "names with a folder that nobody can read" ["t/triple"] (offered :prefix "t/tr"))
(.setReadable closed true)
(.setExecutable closed true)
(.delete closed)
(check "parameters on lines of their own" "[f]\n[f xs]\n[f xs & more]" (:arglists-str (about "info" :symbol "map")))
(check "a special form" ["(if test then else?)" "true" nil] ((juxt :forms-str :special-form :arglists-str) (about "info" :symbol "if")))
(check "eldoc" [["f"] ["f" "xs"] ["f" "xs" "&" "more"]] (:eldoc (about "eldoc" :sym "map")))
(check "no answer" [["done" "no-info"] ["done" "no-eldoc"]] [(:status (about "info" :sym "nope")) (:status (about "eldoc" :sym "nope"))])
(check "the namespaces" true (set/subset? #{"app.main" "app.lib.tools" "clojure.string"} (set (:ns-list (about "ns-list" :filter-regexps [])))))
(check "the class path" [(.getCanonicalPath folder)] (:classpath (about "classpath")))
(check "a function of Blood" ["[path]" true] ((juxt :arglists-str #(str/includes? (str (:doc %)) "fn read_text(path: str) -> str")) (about "info" :sym "std.sys.Fs/read_text")))
(check "names of Blood" true (boolean (some #{"std.sys.Fs/write_atomic"} (offered :prefix "std.sys.Fs/write_a"))))
(spit (io/file folder "own_blood.blood") "namespace app.own_blood\n\n/// Two times.\npub fn twice_it(n: i64) -> i64 { n * 2 }\n")
;; One question waits 3 seconds for Blood, and a busy computer needs more.
(check "a function of Blood in a namespace with a `-`" "[n]" (some (fn [_] (:arglists-str (about "info" :sym "app.own-blood/twice_it"))) (range 20)))
;; A method in another file than its `defmulti` or its protocol.
(def shapes (io/file folder "lib/shapes.bloonk"))
(def squares (io/file folder "lib/squares.bloonk"))
(spit shapes "(ns app.lib.shapes)\n(defmulti area :shape)\n(defprotocol Named\n  (label [x]))\n(defmethod area ::round [_] 0)\n")
(spit squares "(ns app.lib.squares (:require [app.lib.shapes :as s]))\n(derive ::four ::s/round)\n(defmulti corners identity)\n(defmethod s/area :square [x] (:w x))\n(prefer-method corners ::four ::s/round)\n(defn boxed [zed] (reify s/Named (label [_] zed)))\n")
(defn in-squares [op & more] (apply about op :ns "app.lib.squares" more))
(check "a `defmulti` of another file" [["s/area"] [(url (.getCanonicalPath shapes)) 2] "app.lib.shapes"]
       [(map :candidate (:completions (in-squares "completions" :prefix "s/ar"))) ((juxt :file :line) (in-squares "info" :sym "s/area")) (:ns (in-squares "info" :sym "s/area"))])
(check "a method gives no name" [["done" "no-info"] [(url (.getCanonicalPath squares)) 3]] [(:status (in-squares "info" :sym "area")) ((juxt :file :line) (in-squares "info" :sym "corners"))])
(check "tags" [["::s/round"] ["::four"] [] [":app.lib.squares/four"]]
       (map #(map :candidate (:completions (in-squares "completions" :prefix %))) ["::s/ro" "::fo" "::ro" ":app.lib.squares/f"]))
(check "locals of a `reify`" ["zed" "zip"] (map :candidate (filter #(= "local" (:type %)) (:completions (in-squares "complete" :symbol "z" :context "(defn boxed [zed] (reify s/Named (label [zip] __prefix__)))")))))
(check "the source of a function of a protocol" true (str/includes? (:out (in "(clojure.repl/source s/label)" :ns "app.lib.squares")) "lib/shapes.bloonk:3\n(defprotocol Named\n"))
(check "a refused method" #{"eval-error" "done"} (:status (in "(defmethod s/area :bad [_] (println 1))" :ns "app.lib.squares")))
(check "a line after a refused one" ["2"] (:values (in "(s/area {:shape :square :w 2})" :ns "app.lib.squares")))
(check "a method in a line" ["#'app.lib.shapes/area" "9"] (:values (in "(defmethod s/area :nine [_] 9) (s/area {:shape :nine})" :ns "app.lib.squares")))
(.delete squares)
(.delete shapes)
;; Half of a form, as an editor with brackets in pairs writes it.
(def half (io/file folder "lib/half.bloonk"))
(spit half "(ns app.lib.half)\n(defn whole [] 1)\n(defprotocol Later\n  ())\n")
(check "a protocol with nothing in it" ["app.lib.half/whole"] (offered :prefix "app.lib.half/wh"))
;; A mistake in a big file does not make the answer slow.
(let [text (apply str "(ns app.lib.half)\n" (map #(str "(defn g" % " [a b] (+ a b))\n") (range 40000)))
      seconds (fn [t] (spit half t) (let [start (System/nanoTime) n (count (offered :prefix "app.lib.half/g3999"))] (check "names of a big file" 11 n) (/ (- (System/nanoTime) start) 1e9)))
      fine (seconds text)
      broken (seconds (str text "(defn last [a"))]
  (check "a big file with a mistake is as fast" [] (if (< broken (+ 1 (* 5 fine))) [] [fine broken])))
(.delete half)
(check "with no ns, the names of all files" ["triple"] (map :candidate (:completions (ask-last {:op "complete" :symbol "trip"}))))
(let [answer (future (ask client {:op "eval" :session session :id "long" :code endless :ns "app.main"}))
      _ (Thread/sleep 1000)
      start (System/nanoTime)]
  (check "a name while a line runs" ["t/triple"] (offered :prefix "t/tr"))
  (check "the answer does not wait for the line" [true false] [(< (- (System/nanoTime) start) 1000000000) (realized? answer)])
  (ask client {:op "interrupt" :session session :interrupt-id "long"})
  @answer)
(check "a line that ran is a name" ["later-one"] (do (in "(def later-one 1)" :ns "app.main") (offered :prefix "later")))
(check "the parameters of the function that runs" [["#'app.main/twelve"] [["a" "b"]] 10]
       [(:values (in "(defn twelve [a b] a)" :ns "app.main")) (:eldoc (about "eldoc" :sym "twelve")) (:line (about "info" :sym "twelve"))])
(check "the words before `doc`" ["nil"] (:values (in "(require 'clojure.repl)" :ns "app.main")))
(check "`doc` in an editor" true (str/includes? (:out (in "(clojure.repl/doc map)" :ns "app.main")) "([f xs])"))
(check "`apropos` gives a list" ["(clojure.core/sort clojure.core/sort-by)"] (:values (in "(apropos \"sort\")" :ns "app.main")))
(ask client {:op "load-file" :session session :file changed :file-path main})

;; A file of a package below the folder of the server.
(def other (io/file folder "other/main.bloonk"))
(io/make-parents other)
(spit (io/file folder "other/package.blood") "Package { name: \"other\" }")
(spit other "(ns other.main)\n(defn seven \"Seven.\" [] 7)\n")
(check "another package before its first line" [] (:completions (ask-last {:op "completions" :session session :ns "other.main" :prefix "seve"})))
(ask client {:op "load-file" :session session :file (slurp other) :file-path (str other)})
(check "a line in another package" ["7"] (:values (in "(seven)" :ns "other.main" :file (str other))))
(check "names of another package" [["seven"] [(url (.getCanonicalPath other)) 2] true]
       [(map :candidate (:completions (ask-last {:op "completions" :session session :ns "other.main" :prefix "seve"})))
        ((juxt :file :line) (ask-last {:op "info" :session session :ns "other.main" :symbol "seven"}))
        (contains? (set (:ns-list (about "ns-list"))) "other.main")])

;; Two editors, and one of them goes away in the middle of an endless line.
(with-open [other (nrepl/connect :port port)]
  (nrepl/message (nrepl/client other 100) {:op "eval" :code endless :ns "app.main"}))
(check "a line of an editor that is gone ends" ["1"] (:values (in "x" :ns "app.main")))

;; What is no message ends only its own connection.
(with-open [s (java.net.Socket. "localhost" (int port))]
  (.write (.getOutputStream s) (.getBytes "POST / HTTP/1.1\r\nHost: localhost\r\n\r\n2:op"))
  (check "HTTP is refused" -1 (.read (.getInputStream s))))
(check "after HTTP" ["3"] (:values (in "(+ 1 2)" :ns "app.main")))

;; Connections that end before the server takes them, or that never end.
(defn socket [] (doto (java.net.Socket. "localhost" (int port)) (.setSoTimeout 5000)))
(defn send-to [s text] (.write (.getOutputStream s) (.getBytes text)))
(def question "d2:op8:describee")
(defn answers? "True when the server takes one more editor." []
  (try (with-open [s (socket)] (send-to s question) (pos? (.read (.getInputStream s)))) (catch java.io.IOException _ false)))
(defn soon? [f] (boolean (some (fn [_] (or (f) (Thread/sleep 100))) (range 200))))

(dotimes [_ 300] (try (doto (java.net.Socket. "localhost" (int port)) (.setSoLinger true 0) .close) (catch java.io.IOException _)))
(check "after many connections that ended at once" true (soon? answers?))
(let [idle (atom [])]
  (check "one editor too many" true (soon? #(do (try (swap! idle conj (socket)) (catch java.io.IOException _)) (not (answers?)))))
  (check "with many editors" ["3"] (:values (in "(+ 1 2)" :ns "app.main")))
  (run! #(.close %) @idle)
  (check "after many editors" true (soon? answers?)))

;; An editor that asks and never reads.
(with-open [s (socket)]
  (let [code "(dotimes [i 200000] (println \"a line that is a bit longer than the other ones\" i))"]
    (send-to s (str "d2:op4:eval2:ns8:app.main4:code" (count code) ":" code "e"))
    (future (try (dotimes [_ 100000] (send-to s question)) (catch java.io.IOException _)))
    (Thread/sleep 1000)
    (check "with an editor that does not read" ["3"] (:values (in "(+ 1 2)" :ns "app.main")))))

(.close connection)
(let [children (mapv identity (iterator-seq (.iterator (.descendants (.toHandle process)))))]
  (.destroy process)
  (check "the server ends well" 0 (.waitFor process))
  (Thread/sleep 300)
  (check "its programs are gone" [] (filterv #(.isAlive %) children)))
(check "the file with the port is gone" false (.exists (io/file folder ".nrepl-port")))

;; Clojure goes on after a failure in the middle, and Bloonk stops, as in its terminal. So this is not in the list above.
(println (if (zero? @problems) "all the same" (str @problems " DIFFERENT, see " folder)))
(when (zero? @problems) (sh "rm" "-r" (str folder)))
(shutdown-agents)
(System/exit (if (zero? @problems) 0 1))
