;; Random programs of more than one file must mean the same in Bloonk and in real Clojure: a method can be in another file than its
;; `defmulti` or its `defprotocol`. All programs are in one package, and only the files that a program needs count for it.
;; Some files use libraries of Clojure, also in the value of a method.
;; Usage: clojure -M test/files.clj BLOONK SEED COUNT, and `wasm` after it for WebAssembly
(require '[clojure.java.io :as io]
         '[clojure.java.shell :refer [sh]]
         '[clojure.string :as str])

(let [[bloonk seed total kind] *command-line-args*]
  (def bloonk (.getAbsolutePath (io/file bloonk)))
  (def random (java.util.Random. (* 7919 (parse-long seed))))
  (def total (parse-long total))
  (def wasm? (= kind "wasm")))

(defn below [n] (.nextInt random n))
(defn pick [xs] (nth (vec xs) (below (count xs))))
(def other "The numbers for each `reify`." (java.util.Random. (parse-long (second *command-line-args*))))
(defn other-of [xs] (nth xs (.nextInt other (count xs))))
(defn chance [n] (zero? (below n)))
(defn some-of [n f] (vec (repeatedly (below (inc n)) f)))

(def values [:a :b-c :x/y 1 -2 "a" "" nil true [:a 1] [] [[:a]] ''q {:k :a} :none])
(def parents-of-tags "Only these have methods, so that no answer depends on the hidden order of Clojure." [:r/p0 :r/p1])
(def tags [:r/t0 :r/t1 :r/t2])
(def kinds '[String Long Number Double Boolean nil Object clojure.lang.Keyword clojure.lang.Symbol clojure.lang.IPersistentMap clojure.lang.IPersistentVector clojure.lang.IRecord])
(def names "Two files can have equal names. One file has a `-` in its name." '[one two-b three four five])

(defn defined [file] (concat (when (:multi file) '[pick]) (when (:protocol file) '[Named label both]) (when (:record file) '[->Rec]) (when (:made file) '[made])))

(defn referred "The names from `:refer`. A name of the file itself cannot be there too." [file home] (when ((:refers file) home) (remove (set (defined file)) (defined ((:of file) home)))))

(defn called "How `file` writes the name `x` of the file `home`." [file home x]
  (if (or (= home (:name file)) (some #{x} (referred file home))) x (symbol (str "to-" home) (str x))))

(def union "Each way to write `clojure.set/union`, and what its file needs."
  '{set/union [clojure.set :as set] union [clojure.set :refer :all] clojure.set/union clojure.set, set/union' [clojure.set :as set :refer [select]]})
(defn plain-name [x] (if (= x 'set/union') 'set/union x))

(defn body [i] (pick [(list 'here i 'x) i [(keyword (str "k" i)) (list 'here i 'x)] (list 'str i "-" (list 'here 0 'x))]))

(defn body-of [file i]
  (if-let [u (when (zero? (.nextInt other 3)) (plain-name (:union file)))]
    (other-of [(list 'count (list u #{'x} #{i})) (list u #{i} #{i}) '(walk/postwalk (fn [y] (if (number? y) (inc y) y)) x) (list 'walk/postwalk-replace {1 i} '[x])])
    (body i)))

(defn apart "In a record, each list of parameters stands alone." [[name & code :as method]] (if (vector? (first code)) [method] (map #(cons name %) code)))

(defn new-file
  "`before` are the files that this one can need."
  [name before]
  (let [needs (if (empty? before) [] (vec (distinct (cons (pick before) (some-of 3 #(pick before))))))
        file {:name name :needs (map :name needs) :refers (set (filter (fn [_] (chance 3)) (map :name (take 1 needs)))) :of (zipmap (map :name needs) needs)}
        homes (conj needs file)
        file (assoc file :union (other-of (conj (vec (keys union)) nil nil)))
        multi (when-not (chance 4) 'pick)
        protocol (when-not (chance 4) 'Named)
        file (assoc file :multi multi :protocol protocol :record (when-not (chance 3) 'Rec))
        homes (conj needs file)
        types (fn [] (let [with (filter :record homes)] (if (and (seq with) (chance 2)) (pick with) (pick kinds))))
        impls (fn [] (into [(list 'label '[x] (body-of file (below 9)))] (when-not (chance 3) [(if (chance 2) (list 'both '[x y] [(below 9) 'y]) (list 'both (list '[x] (below 9)) (list '[x y] ['y (below 9)])))])))
        with-multi (filter :multi homes)
        with-protocol (filter :protocol homes)
        ;; Clojure refuses a second group of methods for a protocol that is in the `defrecord` already.
        inline (when (and (:record file) (seq with-protocol) (chance 2)) (pick with-protocol))
        inline-of (fn [h] (if (= (:name h) (:name file)) (:name inline) (:inline h)))
        methods (when (seq with-multi)
                  (for [[h v] (distinct (some-of 6 #(vector (pick with-multi) (if (chance 6) :default (pick (concat values parents-of-tags parents-of-tags))))))]
                    (list 'defmethod (called file (:name h) 'pick) (if (and (:union file) (= v :none)) (list (plain-name (:union file)) #{1} #{:s}) v) '[x] (body-of file (below 9)))))
        extensions (when (seq with-protocol)
                     (for [[h t] (distinct (some-of 5 #(vector (pick with-protocol) (types)))) :when (not (and (map? t) (= (inline-of t) (:name h))))]
                       (let [code (list* (called file (:name h) 'Named) (impls))]
                         ;; In Clojure, a record of another file has the name of its class.
                         (with-meta (list* 'extend-type (if (map? t) (called file (:name t) 'Rec) t) code)
                                    {:clojure (list* 'extend-type (if (map? t) (symbol (str "r." (str/replace (str (:name t)) "-" "_") ".Rec")) t) code)}))))]
    (assoc file :inline (:name inline) :made (boolean (seq with-protocol)) :forms
           (concat (some-of 2 #(list 'derive (pick tags) (pick parents-of-tags)))
                   [(list 'defn 'here '[n x] [(str name) 'n '(if (map? x) (:k x) x)])]
                   (when multi [(list 'defmulti 'pick (pick '[:k identity (fn [x] (if (map? x) (:k x) x))]))])
                   (when protocol ['(defprotocol Named (label [x]) (both [x] [x y]))])
                   (when (:record file)
                     [(if inline (list* 'defrecord 'Rec '[k] (called file (:name inline) 'Named) (mapcat apart (impls))) '(defrecord Rec [k]))])
                   methods
                   extensions
                   (when (seq with-protocol)
                     [(list 'defn 'made '[k] (list* 'reify (called file (:name (other-of (vec with-protocol))) 'Named)
                                                    (other-of ['[(label [_] (here 1 k)) (both [_ y] [k y])] '[(both [this] [(map? this) k]) (label [_] k)] '[(both [_ {:keys [y] :or {y k}}] [y k])] '[(label [x] (here 2 x))] '[(label [_] [(isa? k :r/p0) (isa? k :r/p1)])]
                                                              [(list 'label '[_] (if (:union file) (list 'count (list (plain-name (:union file)) #{'k} #{1})) 'k))]])))])))))

(defn all-needed [file] (distinct (concat (mapcat all-needed (vals (:of file))) [file])))

(defn new-main [i before]
  (let [file (new-file (symbol (str "main" i)) before)
        all (all-needed file)
        ask (concat (for [h all :when (or (= (:name h) (:name file)) ((:of file) (:name h))) f (concat (when (:multi h) '[pick]) (when (:protocol h) '[label both]))]
                      (called file (:name h) f))
                    [])
        records (for [h all :when (and (:record h) (or (= (:name h) (:name file)) ((:of file) (:name h))))] (list (called file (:name h) '->Rec) (pick values)))
        made (for [h all :when (and (:made h) (or (= (:name h) (:name file)) ((:of file) (:name h))))] (list (called file (:name h) 'made) (other-of [1 2 3 :r/t0])))
        things (vec (concat values tags records [1.5 {} #{1 :s} {:k #{1 :s}}] made))
        ;; A call with no method is a failure in both. The texts differ.
        asked (fn [call] (list 'try call '(catch Throwable e :failed)))]
    (assoc file :forms
           (concat (:forms file)
                   [(list 'defn 'main []
                          (cons 'do (concat [(list 'println (list 'pr-str (vec (for [t tags p parents-of-tags] (list 'isa? t p)))))]
                                            (for [f ask] (list 'println (str f) (list 'pr-str (list 'mapv (list 'fn '[x] (asked (list f 'x))) things))))
                                            (for [f ask :when (str/ends-with? (str f) "both")] (list 'println (list 'mapv (list 'fn '[x] (asked (list f 'x 7))) things)))
                                            (for [h all :when (and (:protocol h) (or (= (:name h) (:name file)) ((:of file) (:name h))))]
                                              (list 'println (list 'mapv (list 'fn '[x] (list 'satisfies? (called file (:name h) 'Named) 'x)) things))))))]))))

(defn head [{:keys [name needs refers] :as file}]
  (let [parts (concat (for [n needs]
                        (into [(symbol (str "r." n)) :as (symbol (str "to-" n))]
                              (when (refers n) [:refer (vec (referred file n))])))
                      (when (:union file) [(union (:union file)) '[clojure.walk :as walk]]))]
    (concat (list 'ns (symbol (str "r." name))) (when (seq parts) [(cons :require parts)]))))

(def files (reduce (fn [out name] (conj out (new-file name out))) [] names))
(def mains (mapv #(new-main % files) (range total)))
(def folder (.toFile (java.nio.file.Files/createTempDirectory "bloonk-files" (make-array java.nio.file.attribute.FileAttribute 0))))

(defn plain "The text of a `reify` is not the same in both, and the order in a set neither."
  [text]
  (str/replace (str/replace text #"#\{([^{}]*)\}" (fn [[_ items]] (str "#{" (str/join " " (sort (str/split items #" "))) "}")))
               #"#object\[\S+ \S+ \\*\"[^\"]*\"\]|#r\.\S+/reify-\d+\{[^{}]*\}" "a-reify"))

(defn in-clojure [main]
  (alter-var-root #'clojure.core/global-hierarchy (constantly (make-hierarchy)))
  (doseq [f (all-needed main)] (remove-ns (symbol (str "r." (:name f)))))
  (doseq [f (all-needed main)]
    (dosync (commute @#'clojure.core/*loaded-libs* conj (symbol (str "r." (:name f)))))
    (binding [*ns* (create-ns (symbol (str "r." (:name f))))]
      (refer-clojure)
      (when (> (count (head f)) 2) (eval (head f)))
      (doseq [form (:forms f)] (eval (or (:clojure (meta form)) form)))))
  (with-out-str ((ns-resolve (symbol (str "r." (:name main))) 'main))))

(spit (io/file folder "package.blood") "Package { name: \"r\" }\n")
(.mkdir (io/file folder "lib"))
(doseq [f (concat files mains)]
  (spit (io/file folder (if (some #{f} files) "lib" ".") (str (:name f) ".bloonk")) (str/join "\n" (map pr-str (cons (head f) (:forms f))))))

(let [results (doall (for [m mains
                           :let [file (str (:name m) ".bloonk")
                                 {:keys [exit out err]} (if wasm?
                                                          (let [built (sh bloonk "build" file "--target" "wasm" "-o" "out.wasm" :dir folder)]
                                                            (if (zero? (:exit built)) (sh "node" (.getAbsolutePath (io/file (.getParent (io/file *file*)) "wasm.mjs")) "out.wasm" :dir folder) built))
                                                          (sh bloonk "run" file :dir folder))]]
                       {:name (:name m) :want (plain (in-clojure m)) :got (plain (if (zero? exit) out (str out err)))}))
      different (remove #(= (:want %) (:got %)) results)]
  (doseq [{:keys [name want got]} different]
    (println "DIFFERENT" name)
    (doseq [[w g] (map vector (concat (str/split-lines want) (repeat nil)) (str/split-lines got)) :when (not= w g)] (println "   Clojure:" w "\n   Bloonk: " g)))
  (println total "random programs of more than one file," (count (str/split-lines (apply str (map :want results)))) "lines," (count different) "are different, in" (str folder))
  (shutdown-agents)
  (System/exit (if (empty? different) 0 1)))
