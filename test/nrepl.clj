;; An editor must get the same answers from `bloonk nrepl` and from the real nREPL server of Clojure.
;; After that come the things that only Bloonk has: files, places in files, and crashes.
;; Usage: clojure -J-Djdk.attach.allowAttachSelf -Sdeps '{:deps {nrepl/nrepl {:mvn/version "1.3.1"}}}' -M test/nrepl.clj BLOONK
(require '[clojure.java.io :as io]
         '[clojure.java.shell :refer [sh]]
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
  (let [all (nrepl/message client message)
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
        note (fn [what answer] (swap! out conj [what (-> (dissoc answer :all :new-session) (update :err (complement empty?)))]))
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

;; Two editors, and one of them goes away in the middle of an endless line.
(with-open [other (nrepl/connect :port port)]
  (nrepl/message (nrepl/client other 100) {:op "eval" :code endless :ns "app.main"}))
(check "a line of an editor that is gone ends" ["1"] (:values (in "x" :ns "app.main")))

;; What is no message ends only its own connection.
(with-open [s (java.net.Socket. "localhost" (int port))]
  (.write (.getOutputStream s) (.getBytes "POST / HTTP/1.1\r\nHost: localhost\r\n\r\n2:op"))
  (check "HTTP is refused" -1 (.read (.getInputStream s))))
(check "after HTTP" ["3"] (:values (in "(+ 1 2)" :ns "app.main")))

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
