;; Random programs must mean the same in Bloonk and in real Clojure.
;; Makes COUNT expressions from the number SEED, runs each one in both, and compares the results.
;; Usage: clojure -M test/random.clj BLOONK SEED COUNT, or test/play.mjs in place of BLOONK for the REPL of the web page
(require '[clojure.edn :as edn]
         '[clojure.java.io :as io]
         '[clojure.java.shell :refer [sh]]
         '[clojure.string :as str])

(let [[bloonk seed total] *command-line-args*]
  (def bloonk (.getAbsolutePath (io/file bloonk)))
  (def random (java.util.Random. (parse-long seed)))
  (def total (parse-long total)))

(defn pick [xs] (nth xs (.nextInt random (count xs))))
(defmacro one-of
  "The value of one of `xs`. The others do not run."
  [& xs]
  `(case (.nextInt random ~(count xs)) ~@(mapcat vector (range) xs)))
(defn chance [n] (zero? (.nextInt random n)))

(declare expr)

(defn plain
  "Hides the type of `x` from Bloonk, so that the same work runs with types and without."
  [x]
  (if (chance 2) (list 'same x) x))

(defn names [env kind] (keep (fn [[n k]] (when (= k kind) n)) env))

(defn number [env d]
  (if (zero? d)
    (plain (or (when (chance 2) (some-> (seq (names env :int)) pick)) (- (.nextInt random 20) 9)))
    (let [n #(expr :int env (dec d))]
      (one-of (list '+ (n) (n)) (list '- (n) (n)) (list '* (n) (n)) (list '+ (n) (n) (n)) (list '- (n))
             (list 'inc (n)) (list 'dec (n))
             ;; The second number can be 0, and then both must fail.
             (list 'quot (list 'same (n)) (n)) (list 'rem (list 'same (n)) (n)) (list 'mod (list 'same (n)) (n))
             (list 'count (expr :vec env (dec d))) (list 'count (expr :map env (dec d))) (list 'count (expr :str env (dec d)))
             (list 'reduce '+ (n) (expr :vec env (dec d)))
             (let [a (gensym "a") b (gensym "b")]
               (list 'reduce (list 'fn [a b] (expr :int (assoc env a :int b :int) (dec d))) (n) (expr :vec env (dec d))))
             (list 'get (expr :vec env (dec d)) (.nextInt random 4) (n))
             (list 'get (expr :map env (dec d)) (pick [:a :b :c]) (n))
             (let [i (gensym "i") acc (gensym "acc")]
               (list 'loop [i 0 acc (list 'same (n))]
                     (list 'if (list '< i (.nextInt random 4)) (list 'recur (list 'inc i) (expr :int (assoc env i :int acc :int) (dec d))) acc)))))))

(defn truth [env d]
  (if (zero? d)
    (plain (chance 2))
    (let [n #(expr :int env (dec d)) b #(expr :bool env (dec d)) x #(expr (pick [:int :str :vec :map :key]) env (dec d))]
      (one-of (list (pick '[< > <= >=]) (n) (n)) (list '= (n) (n)) (list 'not= (n) (n)) (list 'not (b))
             (list 'and (b) (b)) (list 'or (b) (b)) (list '= (list 'same (x)) (list 'same (x)))
             (list 'contains? (expr :map env (dec d)) (pick [:a :b :c]))
             (list 'nil? (list 'same (x))) (list 'nil? (list 'get (list 'same (expr :map env (dec d))) :c))))))

(defn text [env d]
  (if (zero? d)
    (plain (pick ["" "a" "b c" "é\"" "$x" "{y}"]))
    (one-of (list 'str (expr :any env (dec d)) (expr :str env (dec d))) (list 'str (expr :int env (dec d)))
           (list 'pr-str (expr :any env (dec d))))))

(defn numbers [env d]
  (if (zero? d)
    (plain (vec (repeatedly (inc (.nextInt random 3)) #(- (.nextInt random 9) 4))))
    (let [v #(expr :vec env (dec d)) x (gensym "x") inner (assoc env x :int)]
      (one-of (list 'conj (list 'vec (v)) (expr :int env (dec d)))
             (list 'vec (list 'map (list 'fn [x] (expr :int inner (dec d))) (v)))
             (list 'vec (list 'filter (list 'fn [x] (expr :bool inner (dec d))) (v)))
             (list 'vec (list 'map (pick '[inc dec (partial + 2) (comp inc dec)]) (v)))
             (list 'assoc (list 'vec (list 'same (v))) 0 (expr :int env (dec d)))
             (vec (repeatedly (inc (.nextInt random 3)) #(expr :int env (dec d))))))))

(defn table [env d]
  (if (zero? d)
    (plain (into {} (map (fn [k] [k (.nextInt random 9)]) (pick [[:a] [:a :b] [:b :c]]))))
    (let [m #(expr :map env (dec d))]
      (one-of (list 'assoc (list 'same (m)) (pick [:a :b :c]) (expr :int env (dec d)))
             (list 'dissoc (list 'same (m)) (pick [:a :b :c]))
             {(pick [:a :b]) (expr :int env (dec d)) :c (expr :int env (dec d))}))))

(defn any-kind [kind env d]
  (let [x #(expr kind env (dec d)) n (gensym "n") e (gensym "e") other (pick [:int :str :bool :vec :map])]
    (one-of (list 'if (expr :bool env (dec d)) (x) (x))
           (list 'let [n (expr other env (dec d))] (expr kind (assoc env n other) (dec d)))
           (list 'do (expr other env (dec d)) (x))
           (list 'cond (expr :bool env (dec d)) (x) :else (x))
           (list 'when-let [n (list 'same (expr other env (dec d)))] (expr kind (assoc env n other) (dec d)))
           (list 'case (list 'same (expr :int env (dec d))) 0 (x) (list 1 2) (x) (x))
           (list '-> (x) (list 'same))
           (list (list 'fn [n] (expr kind (assoc env n other) (dec d))) (expr other env (dec d)))
           (list 'try (x) (list 'catch 'Exception e (x)))
           (list 'try (list 'if (expr :bool env (dec d)) (list 'throw (list 'ex-info "no" {:n (expr :int env (dec d))})) (x))
                 (list 'catch 'Exception e (x)) (list 'finally nil)))))

(defn expr [kind env d]
  (cond
    (= kind :any) (expr (pick [:int :str :bool :vec :map :key]) env d)
    (and (pos? d) (chance 3)) (any-kind kind env d)
    ;; A value of the wrong kind, which only shows when the program runs.
    (and (= kind :int) (chance 40)) (list 'same (pick ["a" :a true nil {:a 1} [1]]))
    :else (case kind
            :int (number env d)
            :bool (truth env d)
            :str (text env d)
            :vec (numbers env d)
            :map (table env d)
            :key (plain (pick [:a :b])))))

(def exprs (vec (repeatedly total #(expr :any {} (inc (.nextInt random 5))))))

(defn in-clojure [x]
  (binding [*ns* (create-ns 'random.clojure)]
    (refer-clojure)
    (eval '(defn same [x] x))
    (try (let [out (eval x)] (if (seq? out) (vec out) out))
         (catch Exception _ :failed))))

(def folder (.toFile (java.nio.file.Files/createTempDirectory "bloonk-random" (make-array java.nio.file.attribute.FileAttribute 0))))

(defn in-bloonk [xs]
  (let [file (io/file folder "random.bloonk")
        code (map-indexed (fn [i x] (str "(defn e" i " []\n  " (pr-str x) ")\n")) xs)
        lines (map (fn [i] (str "  (println (pr-str (try (e" i ") (catch Exception _ :failed))))\n")) (range (count xs)))]
    (spit (io/file folder "package.blood") "Package { name: \"random\" }")
    (spit file (str "(ns random.main)\n(defn same [x] x)\n" (str/join code) "(defn main []\n" (str/join lines) ")\n"))
    (sh bloonk "run" (.getPath file))))

(defn on-the-page [xs]
  (let [line (fn [x] (pr-str (list 'try x '(catch Exception _ :failed))))]
    (update (sh bloonk "repl" :in (str/join "\n" (cons "(defn same [x] x)" (map line xs)))) :out str/replace-first "#'user/same\n" "")))

(let [{:keys [exit out err]} ((if (str/ends-with? bloonk "play.mjs") on-the-page in-bloonk) exprs)
      want (mapv in-clojure exprs)
      got (if (zero? exit) (mapv edn/read-string (str/split-lines out)) [])
      wrong (when (zero? exit) (remove (fn [i] (= (want i) (get got i ::nothing))) (range total)))]
  (when-not (zero? exit) (println "Bloonk refused the program in" (str folder)) (println out err))
  (doseq [i (take 5 wrong)]
    (println "seed" (first (rest *command-line-args*)) "number" i)
    (println "  " (pr-str (exprs i)))
    (println "   Clojure:" (pr-str (want i)) " Bloonk:" (pr-str (get got i ::nothing))))
  (println total "random programs," (count (filter #{:failed} want)) "of them fail," (count wrong) "are different")
  (shutdown-agents)
  (System/exit (if (and (zero? exit) (empty? wrong)) 0 1)))
