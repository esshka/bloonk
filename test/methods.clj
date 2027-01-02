;; Random facts and methods must mean the same in Bloonk and in real Clojure: `derive`, `underive`, `isa?`, `prefer-method`, and the
;; options of `defmulti`. A value can be a set that a library makes. In some cases, the answer of Clojure depends on the hidden order of its table. Then each of its answers is right.
;; Usage: clojure -M test/methods.clj BLOONK SEED COUNT, or test/play.mjs in place of BLOONK for the REPL of the web page
(require '[clojure.edn :as edn]
         '[clojure.set :as set]
         '[clojure.java.io :as io]
         '[clojure.java.shell :refer [sh]]
         '[clojure.string :as str])

(let [[bloonk seed total] *command-line-args*]
  (def bloonk (.getAbsolutePath (io/file bloonk)))
  (def random (java.util.Random. (* 7919 (parse-long seed))))
  (def total (parse-long total)))

(def page? (str/ends-with? bloonk "play.mjs"))

(defn below [n] (.nextInt random n))
(defn pick [xs] (nth (vec xs) (below (count xs))))
(defn chance [n] (zero? (below n)))

(defn quoted [x] (if (symbol? x) (list 'quote x) x))

(defn code "`x` as code that gives it." [x] (cond (vector? x) (mapv code x) (set? x) (list 'set/union #{(first x)} (set (rest x))) :else (quoted x)))

(defn late "`x` as code whose value only the program knows, in some cases." [x] (cond (chance 8) (list 'identity (code x)) (vector? x) (mapv late x) :else (code x)))

(defn doubled? "True when a parent of a tag is above another one too." [h] (some (fn [[_ ps]] (some (fn [p] (some #(isa? h % p) (disj ps p))) ps)) (:parents h)))

(defn derived
  "Random changes of `h`: each one as [word tag parent], and the hierarchy after them. A change that Clojure refuses is not there.
  `underive` of Clojure makes a new hierarchy in a random order, and fails when a doubled fact comes too late."
  [h tags n own?]
  (loop [k 0 h h out []]
    (if (= k n)
      [out h]
      (let [f (if (chance 6) underive derive) a (pick tags) b (pick tags)
            new (try (f h a b) (catch Throwable _ nil))]
        (if (or (nil? new) (= new h) (doubled? h) (and (doubled? new) (not own?))) (recur (inc k) h out) (recur (inc k) new (conj out [(if (= f derive) 'derive 'underive) a b])))))))

(defn value [tags d]
  (cond (and (< d 2) (chance 2)) (vec (repeatedly (inc (below 2)) #(value tags (inc d))))
        (chance 8) (pick [1 "a" nil :plain -2 #{1 :a}])
        :else (pick tags)))

(defn orders [xs] (if (empty? xs) [[]] (for [i (range (count xs)) more (orders (concat (take i xs) (drop (inc i) xs)))] (cons (nth xs i) more))))

(defn answers
  "All that `MultiFn` can answer for `x`: the number of a method, or :two, or :none."
  [h prefers methods default x]
  (let [up (fn [a] (conj (set (ancestors h a)) a))
        wins (fn [a b] (or (isa? h a b) (some (fn [[p q]] (and (contains? (up a) p) (contains? (up b) q))) prefers)))
        fits (filter (fn [[v _]] (isa? h x v)) methods)
        exact (find (into {} methods) x)]
    (cond
      ;; `MultiFn` looks for the value itself first.
      exact #{(val exact)}
      (empty? fits) #{(get (into {} methods) default :none)}
      :else
      (let [all (set (for [order (orders fits)]
                       (second (reduce (fn [best new]
                                         (let [best (if (or (nil? best) (wins (first new) (first best))) new best)]
                                           (if (wins (first best) (first new)) best (reduced [nil :two]))))
                                       nil order))))
            ;; For Bloonk, `isa?` is stronger than a preference.
            better (fn [a b] (or (isa? h a b) (and (not (isa? h b a)) (wins a b))))]
        (if (next all) (into all (for [[v k] fits :when (every? #(better v (first %)) fits)] k)) all)))))

(defn family
  "The forms of one `defmulti` with its tags, and what each question can answer."
  [i]
  (let [own? (chance 3)
        tags (concat (map #(keyword (when-not own? (str "h" i)) (str "t" %)) (range 6)) [(symbol (str "h" i) "s")])
        [changes h] (derived (make-hierarchy) tags 9 own?)
        m (symbol (str "m" i))
        methods (map-indexed (fn [k v] [v k]) (distinct (repeatedly (inc (below 6)) #(if (chance 8) :default (value tags 0)))))
        option (when (chance 3) (pick (cons (value tags 0) (map first methods))))
        default (if (nil? option) :default option)
        ;; Clojure refuses the second one of two that are against each other.
        prefers (reduce (fn [out [a b]]
                          (let [up (fn [x] (conj (set (ancestors h x)) x))]
                            (if (or (= a b) (some (fn [[p q]] (and (contains? (up b) p) (contains? (up a) q))) out)) out (conj out [a b]))))
                        [] (let [side #(if (chance 2) (pick tags) (first (pick methods)))
                                 ;; Without these, a preference decides nothing in most families.
                                 tied (for [[a] methods [b] methods :when (and (not= a b) (not (isa? h a b)) (not (isa? h b a)) (some #(and (isa? h % a) (isa? h % b)) tags))] [a b])]
                             (concat (when (seq tied) [(pick tied)]) (repeatedly (below 4) #(vector (side) (side))))))
        hierarchy (reduce (fn [f [word a b]] (list word f (code a) (code b))) '(make-hierarchy) changes)
        in-function? (chance 2)
        asks (distinct (concat tags (map first methods) [:default] (repeatedly 12 #(value tags 0))))
        x (pick tags)
        [more h2] (derived h tags 3 true)]
    {:forms (concat (if own? (when in-function? [(list 'defn (symbol (str "tree" i)) [] hierarchy)]) (for [[word a b] changes] (list word (code a) (code b))))
                    [(concat (list 'defmulti m 'identity)
                             (when-not (nil? option) [:default (code option)])
                             (when own? [:hierarchy (list 'atom (if in-function? (list (symbol (str "tree" i))) hierarchy))]))]
                    (for [[v k] methods] (list 'defmethod m (if (= v default) (code v) (late v)) '[_] k))
                    (for [[a b] prefers] (list 'prefer-method m (if (chance 2) (list 'identity (code a)) (late a)) (late b))))
     :asks (concat (for [a asks] [(list 'try-it m (code a)) (answers h prefers methods default a)])
                   (for [f '[parents ancestors descendants] t tags]
                     [(if own? (list f hierarchy (code t)) (list f (code t))) #{(@(resolve f) h t)}])
                   (for [_ (range 6) :let [a (value tags 0) b (value tags 0)]]
                     [(if own? (list 'isa? hierarchy (code a) (code b)) (list 'isa? (code a) (code b))) #{(isa? h a b)}])
                   [[(reduce (fn [f [word a b]] (list word f (code a) (code b))) hierarchy more) #{h2}]
                    [(list 'try (list 'do (list 'derive hierarchy (code x) (code (first tags))) :fine) '(catch Throwable _ :refused))
                     #{(try (derive h x (first tags)) :fine (catch Throwable _ :refused))}]])}))

(def families (mapv family (range total)))
(def asks (vec (mapcat :asks families)))
(def helper '(defn try-it [f x] (try (f x) (catch Exception e (if (str/includes? (str/lower-case (ex-message e)) "no method") :none :two)))))

(def folder (.toFile (java.nio.file.Files/createTempDirectory "bloonk-methods" (make-array java.nio.file.attribute.FileAttribute 0))))

(def in-clojure
  (binding [*ns* (create-ns 'random.methods)]
    (refer-clojure)
    (require '[clojure.string :as str] '[clojure.set :as set])
    (doseq [f (cons helper (mapcat :forms families))] (eval f))
    (mapv (fn [[ask _]] (eval ask)) asks)))

(def in-bloonk
  (let [forms (cons helper (mapcat :forms families))
        {:keys [exit out err]}
        (if page?
          (sh bloonk :in (str/join "\n" (concat ["(require '[clojure.string :as str] '[clojure.set :as set])"] (map pr-str forms) [":the-answers"] (map (comp pr-str first) asks))))
          (do (spit (io/file folder "package.blood") "Package { name: \"random\" }")
              (spit (io/file folder "random.bloonk")
                    (str "(ns random.methods (:require [clojure.string :as str] [clojure.set :as set]))\n" (str/join "\n" (map pr-str forms)) "\n"
                         (str/join (map-indexed (fn [i [ask _]] (str "(defn ask" i " [] " (pr-str ask) ")\n")) asks))
                         "(defn main []\n" (str/join (map (fn [i] (str "  (println (pr-str (ask" i ")))\n")) (range (count asks)))) ")\n"))
              (sh bloonk "run" (str (io/file folder "random.bloonk")))))
        lines (str/split-lines out)]
    (when-not (and (zero? exit) (str/blank? err)) (println "in" (str folder) "\n" err))
    (mapv edn/read-string (if page? (rest (drop-while #(not= % ":the-answers") lines)) lines))))

(let [wrong (remove (fn [i] (contains? (second (asks i)) (get in-bloonk i ::nothing))) (range (count asks)))
      ;; Then this file is wrong, and not Bloonk.
      unknown (remove (fn [i] (contains? (second (asks i)) (in-clojure i))) (range (count asks)))]
  (doseq [i (take 5 (concat wrong unknown)) :let [f (first (filter #(some #{(asks i)} (:asks %)) families))]]
    (println (str/join "\n" (map pr-str (:forms f))))
    (println "  " (pr-str (first (asks i))) "\n   Clojure:" (pr-str (in-clojure i)) "of" (pr-str (second (asks i))) " Bloonk:" (pr-str (get in-bloonk i ::nothing))))
  (println (count asks) "questions about" total "functions with methods," (count (filter #(> (count (second %)) 1) asks)) "with more than one right answer,"
           (count wrong) "are different" (if (seq unknown) (str "and " (count unknown) " that this test does not know") ""))
  (shutdown-agents)
  (System/exit (if (and (empty? wrong) (empty? unknown) (= (count in-bloonk) (count asks))) 0 1)))
