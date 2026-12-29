;; Runs the tests of a .bloonk file on real Clojure: the same tests must pass in both.
;; Usage: clojure -M test/clojure.clj FILE.bloonk
(require '[clojure.test :as t])

(defn drop-types
  "Removes each `:- type` pair."
  [forms]
  (loop [in (seq forms), out []]
    (cond
      (nil? in) out
      (= :- (first in)) (recur (nnext in) out)
      :else (recur (next in) (conj out (first in))))))

(defn untype [form]
  (cond
    (and (seq? form) (= '? (first form))) (untype (second form))
    (seq? form) (apply list (map untype (drop-types form)))
    (vector? form) (mapv untype (drop-types form))
    (map? form) (dissoc (into {} (map (fn [[k v]] [k (untype v)]) form)) :needs :fails)
    :else form))

(defn portable?
  "`main` talks to Blood, so only Blood can run it."
  [form]
  (not (and (seq? form) (= 'defn (first form)) (= 'main (second form)))))

(let [file (first *command-line-args*)
      [[_ ns-name & [[_ & libs]]] & forms] (read-string (str "[" (slurp file) "\n]"))]
  (binding [*ns* (create-ns ns-name)]
    (refer-clojure)
    (when libs (apply require libs))
    (require '[clojure.test :refer [deftest is]])
    (doseq [form forms :when (portable? form)]
      (eval (untype form))))
  (let [{:keys [test fail error]} (t/run-tests ns-name)]
    (when (or (zero? test) (pos? (+ fail error)))
      (System/exit 1))))
