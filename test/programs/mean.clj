;; What a random program means, in Clojure. Types become checks, and services become maps of functions.

(def types "What each type of all programs holds: a map of fields for a struct, and pairs of a variant and its fields for an enum." (atom {}))
(def takes "The types of the parameters of each function." (atom {}))
(def gives "The type of the result of each function of a service." (atom {}))
(def ^:dynamic *own* "The namespace of the program." nil)
(def ^:dynamic *before* "The namespace that the program calls `prev`." nil)

(defn full
  "`S0` as `random.p1/S0`, and `prev/S0` as `random.p0/S0`."
  [x]
  (cond (not (symbol? x)) x
        (nil? (namespace x)) (symbol (str *own*) (name x))
        (= "prev" (namespace x)) (symbol (str *before*) (name x))
        :else (symbol (str *own* "." (namespace x)) (name x))))

(def plain '#{bloonk.data.Val i64 u64 f64 str bool Percent Vec Map Option})
(defn full-type [t] (cond (seq? t) (doall (map full-type t)) (or (nil? t) (plain t)) t :else (full t)))

(def ^:dynamic *layers* {})

(defn world
  "The services after `(provide layers ..)`. A layer sees all others, and the outer one in place of itself."
  [layers]
  (let [seen (map (fn [_] (atom nil)) layers)
        made (mapv (fn [layer s] (layer s)) layers seen)]
    (doseq [[i s] (map-indexed vector seen)] (reset! s (apply merge *layers* (concat (take i made) (drop (inc i) made)))))
    (apply merge *layers* made)))

(defn as
  "`x`, if it fits `type`."
  [type x]
  (let [[head arg other] (if (seq? type) type [type])
        known (@types head)
        all (fn [fields m] (into (array-map) (map (fn [[k t]] [k (as t (get m k))]) fields)))
        fits (case head
               (nil bloonk.data.Val) true, i64 (int? x), u64 (and (int? x) (>= x 0)), Percent (and (int? x) (<= 0 x 100)), f64 (double? x), str (string? x), bool (boolean? x)
               Vec (vector? x), Map (map? x), Option true
               (if (map? known) (map? x) (contains? (into {} known) (if (vector? x) (first x) x))))]
    (when-not fits (throw (ex-info (str "wanted " type) {})))
    (case head
      (nil bloonk.data.Val i64 u64 Percent f64 str bool) x
      Vec (mapv #(as arg %) x)
      Map (into {} (map (fn [[k v]] [(as arg k) (as other v)]) x))
      Option (when (some? x) (as arg x))
      (cond (map? known) (all known x)
            (vector? x) [(first x) (all (get (into {} known) (first x)) (second x))]
            :else x))))

(defn pairs
  "The names in `[a :- T b]`, each one with its type or nil."
  [names]
  (when-let [[n & more] (seq names)]
    (if (= :- (first more)) (cons [n (full-type (second more))] (doall (pairs (drop 2 more)))) (cons [n nil] (doall (pairs more))))))

(declare mean)
(defn check "`x`, with a check for a type that `full-type` made." [type x] (if type (list 'user/as (list 'quote type) x) x))
(defn check-all [types xs] (map #(mean %2 %1) (concat types (repeat nil)) xs))

(defn block
  "The steps of a body, whose last value goes to a place of `type`."
  [[x & more] type]
  (let [head (when (seq? x) (first x))]
    (cond (empty? more) (mean x type)
          (= head 'defer) (list 'try (block more type) (list 'finally (mean (second x))))
          (= head 'errdefer) (list 'try (block more type) (list 'catch 'Exception 'problem (mean (second x)) (list 'throw 'problem)))
          :else (list 'do (mean x) (block more type)))))

(defn bindings [bs]
  (when-let [[n & more] (seq bs)]
    (if (= :- (first more))
      (list* n (mean (nth more 2) (full-type (second more))) (bindings (drop 3 more)))
      (list* n (mean (first more)) (bindings (rest more))))))

(defn pairs-of-bindings
  "The names in `[a :- T 1 b 2]`, each one with its type or nil."
  [bs]
  (when-let [[n & more] (seq bs)]
    (if (= :- (first more)) (cons [n (full-type (second more))] (pairs-of-bindings (drop 3 more))) (cons [n nil] (pairs-of-bindings (rest more))))))

(defn function [params body]
  (let [ps (pairs params)]
    (list (mapv first ps) (list 'let (vec (mapcat (fn [[n t]] (when t [n (check t n)])) ps)) body))))

(defn rest-of-function
  "The parameters, the type of the result and the body, from what follows the name."
  [[params & more]]
  (let [[type more] (if (= :- (first more)) [(full-type (second more)) (drop 2 more)] [nil more])]
    [params type (if (and (map? (first more)) (next more)) (rest more) more)]))

(defn variant [path] (keyword (name path)))
(defn enum? [x] (and (symbol? x) (namespace x) (contains? @types (full (symbol (namespace x))))))

(defn make
  "A map with the fields in the order of the type. The values are made in the order of the code."
  [fields values]
  (list 'select-keys (into (array-map) (map (fn [[k v]] [k (mean v (get fields k))]) values)) (vec (keys fields))))

(defn arms [subject clauses type]
  (mapcat (fn [[pattern body]]
            (cond (= '_ pattern) [:else (mean body type)]
                  (symbol? pattern) [(list '= subject (variant pattern)) (mean body type)]
                  :else [(list 'and (list 'vector? subject) (list '= (variant (first pattern)) (list 'first subject)))
                         (let [x (second pattern)]
                           (list 'let [x (if (map? x) (list 'second subject) (list 'val (list 'first (list 'second subject))))] (mean body type)))]))
          (partition 2 clauses)))

(defn catches [clauses to]
  (let [clauses (map rest clauses)]
    (list 'catch 'Exception 'problem
          (concat ['cond]
                  (mapcat (fn [[type n & body]]
                            [(if (= type 'Exception) true (list '= (list 'quote type) '(:type (ex-data problem))))
                             (list 'let [n (if (= type 'Exception) 'problem '(:value (ex-data problem)))] (block body to))])
                          clauses)
                  '[:else (throw problem)]))))

(defn attempt [parts type]
  (let [is (fn [head] (fn [x] (and (seq? x) (= head (first x)))))
        body (remove (some-fn (is 'catch) (is 'finally)) parts)
        clauses (filter (is 'catch) parts)]
    (concat (list 'try (block body type))
            (when (seq clauses) [(catches clauses type)])
            (map (fn [[_ & xs]] (list 'finally (block xs nil))) (filter (is 'finally) parts)))))

(defn mean-call [head args]
  (let [known (or (@takes [(full head) (count args)]) (@takes [(full head) :more]) (@takes (full head)))]
    (cond (and (symbol? head) (namespace head) (not= "prev" (namespace head))) (cons (list 'get 'user/*layers* (list 'quote head)) (check-all known args))
          known (cons head (check-all known args))
          :else (map mean (cons head args)))))

(defn mean
  "`x` as Clojure code, for a place of `type`. As in Bloonk, the check is at the last value of a block, so a `try` around it sees it fail."
  ([x] (mean x nil))
  ([x type]
   (let [[head a b & more] (when (seq? x) x)]
     (case (if (symbol? head) head :none)
       let (list 'let (vec (bindings a)) (block (cons b more) type))
       ;; `identity`: a value from `recur` can be of another class.
       loop (let [bs (partition 2 (bindings a))
                  typed (mapcat (fn [[n t]] (when t [n (check t n)])) (pairs-of-bindings a))]
              (list 'loop (vec (mapcat (fn [[n x]] [n (list 'identity x)]) bs)) (list 'let (vec typed) (mean b type))))
       recur (map mean x)
       do (block (rest x) type)
       if (list 'if (mean a) (mean b type) (mean (first more) type))
       cond (cons 'cond (mapcat (fn [[t v]] [(mean t) (mean v type)]) (partition 2 (rest x))))
       if-let (list 'if-let (vec (bindings a)) (mean b type) (mean (first more) type))
       case (concat (list 'case (mean a)) (mapcat (fn [[constant value :as part]] (if (next part) [constant (mean value type)] [(mean constant type)])) (partition-all 2 (cons b more))))
       match (cons 'cond (arms a (cons b more) type))
       try (if (and (seq? a) (= 'with-timeout (first a))) (mean (last b) type) (attempt (rest x) type))
       throw (if (= 'ex-info (first a))
               (list 'throw (map mean a))
               (list 'throw (list 'ex-info "typed" {:type (list 'quote (first a)) :value (mean a)})))
       provide (list 'binding ['user/*layers* (list 'user/world (mapv (fn [l] (if (seq? l) (mean l) (list l))) a))] (block (cons b more) type))
       race (mean b type)
       (check type
              (cond
                (= x 'Option/None) nil
                (enum? x) (variant x)
                (vector? x) (mapv mean x)
                (map? x) (into (array-map) (map (fn [[k v]] [k (mean v)]) x))
                (not (seq? x)) x
                (= head 'Option/Some) (mean a)
                (= head 'Percent) (mean a 'Percent)
                (enum? head) [(variant head) (make (get (into {} (@types (full (symbol (namespace head))))) (variant head)) a)]
                (map? (@types (full head))) (make (@types (full head)) a)
                :else
                (case head
                  fn (cons 'fn (function a (block (cons b more) nil)))
                  doseq (list* 'doseq (vec (bindings a)) (map mean (cons b more)))
                  for (list 'vec (list 'for (vec (bindings a)) (mean b)))
                  pvalues (mapv mean (rest x))
                  (map pmap) (list 'mapv (mean a) (mean b))
                  filter (list 'filterv (mean a) (mean b))
                  (mean-call head (rest x)))))))))

(def trait-types "The type of the result of each function of a trait." (atom {}))
(defn class-of "What a trait of these programs can tell apart." [x] (cond (map? x) :map (integer? x) :int (string? x) :str (boolean? x) :bool :else :enum))
(defn class-of-type [t] (case t i64 :int, str :str, bool :bool, (if (map? (@types (full t))) :map :enum)))

(defn field-types [names] (into (array-map) (map (fn [[n t]] [(keyword n) t]) (pairs names))))

(defn mean-top
  "The Clojure form for a form of the file. It also keeps what later forms must know."
  [[head n & more]]
  (case head
    deftype nil
    defenum (do (swap! types assoc (full n) (mapv (fn [v] (if (seq? v) [(keyword (first v)) (field-types (second v))] [(keyword v) nil])) (remove map? more))) nil)
    defstruct (do (swap! types assoc (full n) (field-types (first more))) nil)
    defn (let [more (if (string? (first more)) (rest more) more)
               one (fn [more] (let [[params type body] (rest-of-function more)] [(pairs params) type body]))
               lists (if (seq? (first more)) (map one more) [(one more)])]
           (doseq [[ps] lists :let [fixed (take-while #(not= '& (first %)) ps)]]
             (swap! takes assoc [(full n) (if (= fixed ps) (count ps) :more)] (map second fixed)))
           (list* 'defn n (map (fn [[ps type body]] (list (mapv first ps) (block body type))) lists)))
    defmulti (list 'defmulti n (mean (first more)))
    ;; Here a method checks its own values.
    defmethod (let [[params type body] (rest-of-function (rest more))] (list* 'defmethod n (first more) (function params (block body type))))
    deftrait (cons 'do (mapcat (fn [[op & signature]]
                                  (let [[params type body] (rest-of-function signature) ps (pairs params) body (remove :fails body)]
                                    (swap! takes assoc [(full op) (count ps)] (map second ps))
                                    (swap! trait-types assoc (full op) type)
                                    (cons (list 'defmulti op '(fn [x & _] (user/class-of x))) (when (seq body) [(list 'defmethod op :default (mapv first ps) (block body type))]))))
                                more))
    extend-type (cons 'do (map (fn [[op params & body]]
                                 (let [op (symbol (namespace (first more)) (name op))] (list 'defmethod op (class-of-type n) params (block body (@trait-types (full op))))))
                               (rest more)))
    defservice (do (doseq [[op & signature] more
                           :let [[params type] (rest-of-function signature) path (symbol (str n) (str op))]]
                     (swap! takes assoc (full path) (map second (pairs params)))
                     (swap! gives assoc (full path) type))
                   nil)
    deflayer (let [[params [_ service & parts]] (if (vector? (first more)) [(first more) (rest more)] [[] more])
                   state (when (map? (first parts)) (:let (first parts)))]
               (swap! takes assoc (full n) (map second (pairs params)))
               (list 'defn n (mapv first (pairs params))
                     (list 'let (vec (bindings state))
                           (list 'fn '[seen]
                                 (into {} (map (fn [[op names & body]]
                                                 (let [path (symbol (str service) (str op))]
                                                   [(list 'quote path) (list 'fn names (list 'binding '[user/*layers* @seen] (block body (@gives (full path)))))]))
                                               (filter seq? parts)))))))))

(defn in-clojure
  "The lines that the program prints. `before` is the namespace of the program that this one uses."
  [n forms before]
  (binding [*ns* (create-ns n) *own* n *before* before]
    (refer-clojure :exclude '[type name])
    (when before (alias 'prev before))
    (doseq [form forms] (some-> (mean-top form) eval))
    (str/split-lines (with-out-str (eval '(run))))))
