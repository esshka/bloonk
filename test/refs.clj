;; Random transactions and atoms, with random functions in `alter` and `swap!`, must mean the same in Bloonk and in Clojure.
;; Makes COUNT programs from the number SEED, each with three refs and some transactions, or with two atoms.
;; With an even SEED, the functions of the user are in another file.
;; Not here, because Bloonk differs without refs too: a place in a text, and `merge` of `nil`. And `commute`, which is
;; `alter` in Bloonk: Clojure runs its function twice, and refuses an `alter` after it.
;; Usage: clojure -M test/refs.clj BLOONK SEED COUNT
(require '[clojure.edn :as edn]
         '[clojure.java.io :as io]
         '[clojure.java.shell :refer [sh]]
         '[clojure.string :as str])

(def bloonk (.getAbsolutePath (io/file (first *command-line-args*))))
(def seed (parse-long (second *command-line-args*)))
(def total (parse-long (nth *command-line-args* 2)))
(def random (java.util.Random. seed))

(defn pick [xs] (nth xs (.nextInt random (count xs))))
(defn upto [n] (.nextInt random n))
(defn chance [n] (zero? (upto n)))
(defn some-ref [] (pick '[a b c]))
(defn value [] (pick [1 2 -3 :word :k nil [1 2] {:k 1} #{1 2} {:k {:n 1}} []]))
(defn a-key [] (pick [:k :n 0 1 2 "t" [1 2] nil]))

(defn change []
  (pick [(list 'assoc (a-key) (value))
         (list 'assoc (a-key) (value) (a-key) (value))
         (list 'dissoc (a-key))
         (list 'conj (value))
         (list 'conj (value) (value))
         (list 'disj (a-key))
         (list 'into (pick [[1 2] {:n 1 :k 2} [[:k 1]] nil]))
         (list 'merge (pick [{:n 1} {}]))
         (list 'update (a-key) (pick ['inc 'str '(fnil inc 0)]))
         (list 'update (a-key) 'conj (value))
         (list 'update-in [(a-key) (a-key)] 'conj (value))
         (list 'assoc-in [(a-key) (a-key)] (value))
         (list '(fn [x y] [x y]) (value))
         (list 'inc) (list '+ (upto 9)) (list 'count) (list 'vector)]))

;; Functions of the user: `alter` runs a version of them that works on the shared parts of a value.
(def helpers
  '[;; Bloonk knows the type of a plain `2` and refuses `(get 2 :k)`.
    (defn any [x] x)
    ;; For `{:keys [k]}`, a list with a key and no value is a failure in Clojure, and it stays a list in Bloonk.
    (defn as-map [x] (if (map? x) x {:k x}))
    (defn put-all [m ks x] (reduce (fn [z k] (assoc z k x)) m ks))
    (defn deeper [m n] (if (< n 1) m (deeper (assoc m :n n) (dec n))))
    (defn swap-two [a b] (if (map? a) (assoc a :k b) [b a]))
    (defn size [m] (if (coll? m) (count m) 0))
    (defn opened [{:keys [k n] :as all}] (if (map? all) (assoc all :sum [k n]) [k n]))
    (defn walk [m] (loop [z m i 0] (if (< i 3) (recur (conj z [i i]) (inc i)) z)))])

(def fresh-names (atom 0))
(defn new-name [] (symbol (str "v" (swap! fresh-names inc))))

(declare code)
(defn test-of [names depth]
  (pick [(list 'contains? {:k 1} (a-key)) (list 'nil? (code names depth)) (list 'map? (code names depth)) (list '= (code names depth) (code names depth))
         (list '< (list 'size (code names depth)) (upto 3)) (list 'and (code names depth) (code names depth))]))

(defn code
  "Code that uses the locals in `names`. The first ones are values of refs."
  [names depth]
  (let [x (fn [] (code names (dec depth))) m (fn [] (if (chance 3) (x) (pick names)))]
    (if (or (zero? depth) (chance 6))
      (if (chance 4) (list 'any (value)) (pick names))
      (case (int (upto 30))
        (0 1 2) (list 'assoc (m) (a-key) (x))
        3 (list 'assoc (m) (a-key) (x) (a-key) (x))
        4 (list 'dissoc (m) (a-key))
        (5 6) (list 'conj (m) (x))
        7 (list 'get (m) (a-key))
        8 (list 'get (m) (a-key) (x))
        9 (list (pick [:k :n]) (m))
        10 (list 'if (test-of names (dec depth)) (x) (x))
        11 (list 'cond (test-of names (dec depth)) (x) (test-of names (dec depth)) (x) :else (x))
        12 (let [n (new-name)] (list 'let [n (x)] (code (conj names n) (dec depth))))
        13 (let [n (pick names)] (list 'let [n (list 'any (x))] (code names (dec depth))))
        14 (let [z (new-name) i (new-name)] (list 'reduce (list 'fn [z i] (code (conj names z i) (dec depth))) (x) [1 2 :k]))
        15 (let [z (new-name) i (new-name)]
             (list 'loop [z (x) i 0] (list 'if (list '< i 3) (list 'recur (code (conj names z) (dec depth)) (list 'inc i)) z)))
        16 (list 'update (m) (a-key) (pick ['inc 'vector '(fnil inc 0) 'size]))
        17 (let [y (new-name)] (list 'update (m) (a-key) (list 'fn [y] (code (conj names y) (dec depth)))))
        18 (list 'update-in (m) [(a-key) (a-key)] 'conj (x))
        19 (list 'assoc-in (m) [(a-key) (a-key)] (x))
        20 (pick [(list 'into (list 'as-map (m)) (pick [ {:n 1} [[:k 1]]])) (list 'any (list 'into [] (m))) (list 'any (list 'mapv 'any (m))) (list 'any (list 'vec (m)))])
        21 (list 'put-all (m) [1 :k] (x))
        22 (list 'deeper (m) (upto 4))
        23 (list 'swap-two (x) (x))
        24 (list 'opened (list 'as-map (m)))
        25 (list 'walk (m))
        26 (list 'try (x) (list 'catch 'Exception '_ (x)))
        27 (let [n (new-name)] (list 'if-let [n (x)] (code (conj names n) (dec depth)) (x)))
        28 (pick [(list 'any [(x) (x)]) (list 'any {:k (x)}) (list 'any (list 'count (m))) (list 'any (list 'nil? (m))) (list 'get-in (m) [(a-key) (a-key)]) (list 'do (x) (x)) (list '-> (m) (list 'assoc (a-key) (value)) (list 'conj (value)))])
        29 (let [k (new-name) n (new-name)] (list 'let [{k :k n :n :as (pick names)} (list 'as-map (m))] (code (conj names k n) (dec depth))))))))

(defn own-change []
  (case (int (upto 4))
    (0 1) (let [m (new-name)] (list (list 'fn [m] (code [m] 4))))
    2 (let [m (new-name) y (new-name)] (list (list 'fn [m y] (code [m m y] 3)) (value)))
    3 (pick [(list 'put-all [:n 2] (value)) (list 'deeper (upto 4)) (list 'swap-two (value)) '((fn [m] (opened (as-map m)))) '(walk) '(size)])))

(defn part [r]
  (pick [(list 'deref r) (list 'get (list 'deref r) (a-key)) (list 'get (list 'deref r) (a-key) :none)
         (list :k (list 'deref r)) (list 'ensure r)]))

(declare steps)
(defn step [depth]
  (let [r (some-ref)]
    (case (int (upto (if (pos? depth) 9 6)))
      (0 1) (list* 'alter r (change))
      2 (list* 'alter r (own-change))
      3 (list 'ref-set r (value))
      4 (list 'ref-set r (part (some-ref)))
      5 (list 'alter r 'conj (part (some-ref)))
      6 (list* 'dosync (steps (dec depth)))
      7 (list 'try (list* 'dosync (steps (dec depth))) '(catch Exception _ :caught))
      8 (list 'when (list '= (part r) (part (some-ref))) (list 'throw '(ex-info "stop" {}))))))
(defn steps [depth] (vec (repeatedly (inc (upto 4)) #(step depth))))

(defn program []
  (list 'let ['a (list 'ref (value)) 'b (list 'ref (value)) 'c (list 'ref (value))]
        (vec (mapcat (fn [_] [(list 'try (list* 'dosync (conj (steps 2) (part (some-ref)))) '(catch Exception _ :failed)) '[(deref a) (deref b) (deref c)]]) (range (inc (upto 5)))))))

(defn only-functions
  "Each transaction starts with good data and runs one function of the user, so that few of them fail."
  []
  (let [data #(pick [{:k {:n 1} :n [1 2]} {:k [1] 1 {:k 2} "t" :n} {:n {:k {:n 3}} [1 2] {:n 0}} {:k nil :n 2}])]
    (list 'let ['a '(ref nil) 'b (list 'ref (data))]
          (vec (repeatedly 6 #(list 'try (list 'dosync (list 'ref-set 'a (data)) (list* 'alter 'a (own-change))) '(catch Exception _ :failed)))))))

(defn with-atoms
  "In Bloonk, a layer has these atoms."
  []
  (let [data #(pick [(value) {:k {:n 1} :n [1 2]} {:k [1] 1 {:k 2} "t" :n} {:n {:k {:n 3}} [1 2] {:n 0}}])
        read-part (fn [x] (pick [(list 'get (list 'deref x) (a-key)) (list 'get-in (list 'deref x) [(a-key) (a-key)]) (list 'contains? (list 'deref x) (a-key))
                                 (list 'count (list 'deref x)) (list :k (list 'deref x)) (list 'deref x)]))
        step (fn []
               (let [x (pick '[a b]) y (pick '[a b])]
                 (case (int (upto 6))
                   0 (list 'reset! x (pick [(data) (read-part y)]))
                   1 (list* 'swap! x (change))
                   2 (pick [(list 'swap! x 'conj (read-part y)) (list 'swap! x '(fn [m y] (assoc m :y y)) (list 'swap! y 'conj 1)) (list 'swap! x 'put-all [:k 0] (read-part y))])
                   (3 4) (list* 'swap! x (own-change))
                   5 (read-part x))))]
    (list 'let ['a (list 'atom (data)) 'b (list 'atom (data))]
          (vec (mapcat (fn [_] [(list 'try (if (chance 3) (list 'do (step) (step)) (step)) '(catch Exception _ :failed)) '[(deref a) (deref b)]]) (range 6))))))

(def programs (vec (repeatedly total #((pick [program only-functions with-atoms])))))
(doseq [h helpers] (eval h))
(defn in-clojure [x] (try (eval x) (catch Throwable e [:broken (str e)])))
(def folder (.toFile (java.nio.file.Files/createTempDirectory "bloonk-refs" (make-array java.nio.file.attribute.FileAttribute 0))))

(defn function-text [i x]
  (let [[_ [_ [kind] :as atoms] body] x]
    (if (= kind 'atom)
      (str "(defservice S" i " (go []))\n(deflayer L" i " :- S" i " {:let " (pr-str atoms) "} (go [] " (pr-str body) "))\n(defn p" i " [] (provide [L" i "] (S" i "/go)))\n")
      (str "(defn p" i " []\n  " (pr-str x) ")\n"))))

(defn in-bloonk [xs]
  (let [file (io/file folder "refs.bloonk")
        apart? (even? seed)
        code (str/join (map #(str (pr-str %) "\n") helpers))]
    (spit (io/file folder "package.blood") "Package { name: \"random\" }")
    (when apart? (spit (io/file folder "lib.bloonk") (str "(ns random.lib)\n" code)))
    (spit file (str "(ns random.main" (when apart? (str " (:require [random.lib :refer " (mapv second helpers) "])")) ")\n" (when-not apart? code)
                    (str/join (map-indexed function-text xs))
                    "(defn main []\n" (str/join (map (fn [i] (str "  (println (pr-str (p" i ")))\n")) (range (count xs)))) ")\n"))
    (sh bloonk "run" (.getPath file))))

(let [{:keys [exit out err]} (in-bloonk programs)
      want (mapv in-clojure programs)
      got (if (zero? exit) (mapv edn/read-string (str/split-lines out)) [])
      wrong (when (zero? exit) (remove (fn [i] (= (want i) (get got i ::nothing))) (range total)))]
  (when-not (zero? exit) (println "Bloonk refused the program in" (str folder)) (println out err))
  (doseq [i (take 5 wrong)]
    (println "DIFFERENT, seed" seed "number" i)
    (println "  " (pr-str (programs i)))
    (println "   Clojure:" (pr-str (want i)))
    (println "   Bloonk: " (pr-str (get got i ::nothing))))
  (println total "random programs with refs," (count wrong) "are different")
  (shutdown-agents)
  (System/exit (if (and (zero? exit) (empty? wrong)) 0 1)))
