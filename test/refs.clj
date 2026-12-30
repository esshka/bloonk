;; Random transactions must mean the same in Bloonk and with the real refs of Clojure.
;; Makes COUNT programs from the number SEED, each with three refs and some transactions.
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

(defn part [r]
  (pick [(list 'deref r) (list 'get (list 'deref r) (a-key)) (list 'get (list 'deref r) (a-key) :none)
         (list :k (list 'deref r)) (list 'ensure r)]))

(declare steps)
(defn step [depth]
  (let [r (some-ref)]
    (case (int (upto (if (pos? depth) 9 6)))
      (0 1 2) (list* 'alter r (change))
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

(def programs (vec (repeatedly total program)))
(defn in-clojure [x] (try (eval x) (catch Throwable e [:broken (str e)])))
(def folder (.toFile (java.nio.file.Files/createTempDirectory "bloonk-refs" (make-array java.nio.file.attribute.FileAttribute 0))))

(defn in-bloonk [xs]
  (let [file (io/file folder "refs.bloonk")]
    (spit (io/file folder "package.blood") "Package { name: \"random\" }")
    (spit file (str "(ns random.main)\n"
                    (str/join (map-indexed (fn [i x] (str "(defn p" i " []\n  " (pr-str x) ")\n")) xs))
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
