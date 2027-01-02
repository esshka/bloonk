;; `core/docs.clj` has a text for each name that Bloonk knows, its lists of parameters are the ones of Clojure or fewer, and Bloonk
;; takes all of them. Its examples give what they say: in real Clojure, in a compiled program, and in the REPL of the web page.
;; Usage: clojure -Sdeps '{:deps {org.clojure/core.async {:mvn/version "1.6.681"}}}' -M test/docs.clj BLOONK
(require '[clojure.java.io :as io] '[clojure.java.shell :refer [sh]] '[clojure.set :as set] '[clojure.string :as str]
         '[clojure.core.async] '[clojure.edn] '[clojure.repl] '[clojure.test])

(def bloonk (.getAbsolutePath (io/file (first *command-line-args*))))
(def problems (atom 0))
(defn wrong [& what] (swap! problems inc) (apply println "WRONG:" what))

(def lines (remove #(or (str/blank? %) (str/starts-with? % ";")) (str/split-lines (slurp "core/docs.clj"))))
(def docs
  (vec (for [line lines]
         (let [d (read-string line)
               keys-of (map keyword (re-seq #"(?<= :|\{:)(?:name|ns|kind|in|doc)(?= )" (subs line 0 (+ 6 (str/index-of line " :doc \"")))))]
           (when (not= keys-of (filter (set keys-of) [:name :ns :kind :in :doc])) (wrong "the order of the keys" (:name d)))
           (when-not (or (and (contains? d :try) (contains? d :gives)) (contains? d :use)) (wrong "no example" (:name d)))
           (when (> (count (:doc d)) 260) (wrong "a long text" (:name d) (count (:doc d))))
           (when-not (str/ends-with? (:doc d) ".") (wrong "no full stop" (:name d)))
           (merge {:ns 'clojure.core :kind 'function} d (when-let [[_ t g] (re-find #" :try (.*) :gives (.*)\}$" line)] {:code t :answer g}))))))

(doseq [[k n] (frequencies (map (juxt :ns :name) docs)) :when (> n 1)] (wrong "twice" k))

;; The names in the compiler. A new one with no text ends here.
(defn strings [file from to] (let [t (slurp file) a (str/index-of t from) b (str/index-of t to (+ a (count from)))] (map second (re-seq #"\"((?:[^\"\\]|\\.)*)\"" (subs t a b)))))
(def plain #(remove (fn [n] (str/ends-with? n "'")) %))
;; Each library: its namespace, its usual short name, and its names.
(def libraries (for [[_ ns short names] (re-seq #"(?m)^    \(\"(clojure\.\S+)\", \"(\w*)\", \"(.*)\"\),$" (slurp "compiler/library.blood"))] [(symbol ns) (symbol short) (map symbol (str/split names #" "))]))
(def requires (for [[ns short] libraries :when (not= ns 'clojure.test)] [ns :as short]))
(def require-line (str "(require " (str/join " " (map #(str "'" %) requires)) ")\n"))
(when (< (count libraries) 8) (wrong "the table of libraries has only" (map first libraries)))
(def known
  (into (into {} (for [[ns _ names] libraries] [ns (set names)]))
  {'clojure.core (set (map symbol (concat (strings "runtime/function.blood" "pub const CORE" "]\n") (plain (strings "runtime/core.blood" "pub const MORE" "]\n"))
                                          (plain (map second (re-seq #"(?m)^\(defn (\S+)" (slurp "core/functions.bloonk"))))
                                          (plain (map second (re-seq #"(?m)^\(defmacro (\S+)" (slurp "core/macros.bloonk"))))
                                          (strings "compiler/names.blood" "fn is_form" "_ =>")
                                          ;; A function of the user can take the place of these forms, so they are not in the list above.
                                          (remove #{"" "go" "chan"} (strings "compiler/inside.blood" "fn refuse_files_only" "=>\n            fail")) (strings "compiler/inside.blood" "const FACT_CALLS" "]\n"))))
   'clojure.core.async (set (map symbol (strings "compiler/channel.blood" "const ASYNC_NAMES" "]\n")))}))
(doseq [[ns names] known
        :let [have (set (map :name (filter #(or (= ns (:ns %)) (and (= ns 'clojure.core) (#{'bloonk.core 'clojure.test} (:ns %)))) docs)))]
        n (sort (set/difference names have))]
  (wrong "no text for" (str ns "/" n)))

;; What Clojure says about the same names.
(apply require requires)
(defn counts [lists] (map (fn [l] (let [n (count (take-while #(not= '& %) l))] [n (boolean (some #{'&} l))])) lists))
(defn fits? [theirs [n more?]] (some (fn [[m rest?]] (if more? rest? (or (= n m) (and rest? (>= n m))))) theirs))
(def own-shape '#{defn defmacro defmulti defmethod defprotocol deftest fn let ns def Thread/sleep read-string swap! ex-info require eduction})
(doseq [{:keys [ns name kind in]} docs
        :when (and (str/starts-with? (str ns) "clojure.") (not= name 'Thread/sleep) (not= name 'Chan))
        :let [v (ns-resolve ns name) m (meta v) theirs (counts (:arglists m))]]
  (cond (nil? v) (when-not (or (special-symbol? name) (#{'unquote 'unquote-splicing 'thrown?} name)) (wrong "Clojure has no" ns name))
        (= kind 'special-form) (when-not (or (special-symbol? name) (= 'unquote name) (= 'unquote-splicing name)) (wrong "Clojure has a macro or a function" name))
        (not= (= kind 'macro) (boolean (:macro m))) (wrong "the kind of" name))
  (when (and v (not (own-shape name)) (seq theirs)) (doseq [l (map vector in (counts in)) :when (not (fits? theirs (second l)))] (wrong "the parameters of" name (first l) "in Clojure" (:arglists m)))))

;; Bloonk takes them too: the page checks the number of values as the compiler does. Some names do not work there.
(def calls (for [{:keys [ns name kind in]} docs :when (and (= kind 'function) (not= name 'Thread/sleep) (not= ns 'clojure.core.async) (not (str/ends-with? (str ns) ".repl"))) [m rest?] (counts in) n (if rest? [m (+ m 2)] [m])]
             {:name name
              :code (str "(" (when (not= ns 'clojure.core) (str ns "/")) name (str/join (repeat n " 1")) ")")}))
(let [said (java.io.File/createTempFile "bloonk-calls" "")
      _ (sh "sh" "-c" (str "node test/play.mjs repl >" said " 2>&1") :in (str require-line (str/join (map #(str (:code %) "\n:next-call\n") calls))))
      answers (str/split (slurp said) #"(?m)^:next-call\n")]
  (if (not= (count answers) (count calls)) (wrong "the page gave" (count answers) "answers for" (count calls) "calls")
    (doseq [[{:keys [name code]} answer] (map vector calls answers) :when (re-find #"cannot take \d+ values" answer)] (wrong "Bloonk refuses the parameters of" name code answer))))

;; The examples.
(create-ns 'docs.clojure)
(binding [*ns* (the-ns 'docs.clojure)] (refer-clojure) (apply require requires))
(def tried (filter :code docs))
(doseq [{:keys [name gives] code :try} tried]
  (let [got (binding [*ns* (the-ns 'docs.clojure)] (try (let [x (eval code)] (if (seq? x) (doall x) x)) (catch Throwable e [:failed (ex-message e)])))]
    (when (not= got gives) (wrong "in Clojure" name "\n  want:" (pr-str gives) "\n  got: " (pr-str got)))))

(defn compare-lines [where tried said]
  (let [got (str/split-lines (:out said))]
    (if (not= (count got) (count tried))
      (wrong where "gave" (count got) "answers for" (count tried) "\n" (:err said))
      (doseq [[{:keys [name code answer]} g] (map vector tried got) :when (not= g answer)] (wrong where code "\n  want:" answer "\n  got: " g)))))
(def folder (.toFile (java.nio.file.Files/createTempDirectory "bloonk-docs" (make-array java.nio.file.attribute.FileAttribute 0))))
(spit (io/file folder "package.blood") "Package { name: \"docs\" }")
(spit (io/file folder "docs.bloonk")
      (str "(ns docs.main (:require " (str/join " " requires) "))\n" (str/join (map-indexed (fn [i {:keys [code]}] (str "(defn e" i " [] (try " code " (catch Exception e (ex-message e))))\n")) tried))
           "(defn main []\n" (str/join (map (fn [i] (str "  (println (pr-str (e" i ")))\n")) (range (count tried)))) ")\n"))
(compare-lines "compiled" tried (sh bloonk "run" (str (io/file folder "docs.bloonk"))))
(compare-lines "the web page" tried (update (sh "node" "test/play.mjs" "repl" :in (str require-line (str/join "\n" (map :code tried)))) :out str/replace-first "nil\n" ""))

(println (count docs) "names," (count tried) "examples," @problems "problems")
(shutdown-agents)
(System/exit (if (zero? @problems) 0 1))
