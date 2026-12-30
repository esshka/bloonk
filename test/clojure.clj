;; Runs the tests of a .bloonk file on real Clojure: the same tests must pass in both.
;; Usage: clojure -M test/clojure.clj FILE.bloonk, and for channels with `-Sdeps`, as in `all.sh`
(require '[clojure.string :as str]
         '[clojure.test :as t])

(defn drop-types
  "Removes each `:- type` from the text, also inside a macro's template."
  [text]
  (let [parens (fn [inner] (str "\\((?:[^()]|" inner ")*\\)"))]
    (str/replace text (re-pattern (str ":-\\s+(?:" (parens (parens (parens "[^()]"))) "|[^\\s()\\[\\]{}]+)")) "")))

(defn untype [form]
  (cond
    (and (seq? form) (= '? (first form))) (untype (second form))
    (seq? form) (apply list (map untype form))
    (vector? form) (mapv untype form)
    (map? form) (dissoc (into {} (map (fn [[k v]] [k (untype v)]) form)) :needs :fails)
    :else form))

(defn portable?
  "`main` talks to Blood, so only Blood can run it."
  [form]
  (not (and (seq? form) (= 'defn (first form)) (= 'main (second form)))))

(let [file (first *command-line-args*)
      text (drop-types (slurp file))
      [_ ns-name [_ & libs]] (read-string text)]
  (binding [*ns* (create-ns ns-name)]
    (refer-clojure)
    (require '[clojure.test :refer [deftest is]])
    (when libs (apply require libs))
    ;; Read inside the namespace: a ` gives each name the namespace that it is read in.
    (doseq [form (rest (read-string (str "[" text "\n]"))) :when (portable? form)]
      (eval (untype form))))
  (let [{:keys [test fail error]} (t/run-tests ns-name)]
    (when (or (zero? test) (pos? (+ fail error)))
      (System/exit 1))))
