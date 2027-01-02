;; Random programs must mean the same in Bloonk and in real Clojure.
;; Makes COUNT expressions from the number SEED, runs each one in both, and compares the results.
;; With a file in place of SEED, it takes the expressions from there.
;; Usage: clojure -M test/random.clj BLOONK SEED COUNT, or test/play.mjs in place of BLOONK for the REPL of the web page,
;; or `inside` for code in the text of Blood functions
(require '[clojure.edn :as edn]
         '[clojure.java.io :as io]
         '[clojure.java.shell :refer [sh]]
         '[clojure.string :as str])

(set! *print-namespace-maps* false)
(let [[bloonk seed total] *command-line-args*]
  (def bloonk (.getAbsolutePath (io/file bloonk)))
  (def inside? (= bloonk "inside"))
  (def file (when-not (parse-long seed) (read-string (str "[" (slurp seed) "\n]"))))
  (def random (java.util.Random. (or (parse-long seed) 0)))
  (def total (if file (count file) (parse-long total))))

(defn pick [xs] (nth xs (.nextInt random (count xs))))
(defmacro one-of
  "The value of one of `xs`. The others do not run."
  [& xs]
  `(case (.nextInt random ~(count xs)) ~@(mapcat vector (range) xs)))
(defn chance [n] (zero? (.nextInt random n)))

(declare expr endless flow group)

(defn plain
  "Hides the type of `x` from Bloonk, so that the same work runs with types and without."
  [x]
  (if (chance 2) (list 'same x) x))

(defn pattern
  "A random pattern such as `#\"[a-c]+?|^x\"`, with the signs that Bloonk knows."
  []
  (let [sign #(pick ["a" "b" "c" " " "\\." "-" "é" "1" "_" "\\n" "\\|" "\\$" "." "\\s" "\\d" "\\w" "\\S" "\\D" "\\W"])
        set #(str "[" (pick ["" "" "^"]) (str/join (repeatedly (inc (.nextInt random 3)) (fn [] (pick ["a" "b" "a-c" "0-9" "\\s" "\\w" "." "é" "|" "\\]"])))) "]")
        piece #(if (chance 8) (pick ["^" "$"]) (str (if (chance 4) (set) (sign)) (pick ["" "" "" "*" "+" "?" "*?" "+?" "??"])))]
    (re-pattern (str/join "|" (repeatedly (if (chance 4) 2 1) (fn [] (str/join (repeatedly (inc (.nextInt random 3)) piece))))))))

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
             (list (pick '[max min]) (n) (n)) (list 'reduce (pick '[max min]) (n) (expr :vec env (dec d))) (list 'reduce '+ (expr :vec env (dec d)))
             (list 'abs (n)) (list 'nth (expr :vec env (dec d)) (.nextInt random 3) (n)) (list 'last (list 'cons (n) (expr :vec env (dec d))))
             (list 'get-in (list 'same {:a {:b (n)}}) [:a (pick [:b :c])] (n)) (list 'count (list 'partition (inc (.nextInt random 3)) (expr :vec env (dec d))))
             (list 'reduce-kv (list 'fn '[a _ v] '(+ a v)) (n) (expr :map env (dec d))) (list 'compare (n) (n))
             (list 'count (list 'set (expr :vec env (dec d)))) (list 'reduce '+ 0 #{(n)}) (list 'count (list 'disj (list 'set (expr :vec env (dec d))) (n)))
             (list 'count (list 'str/split (expr :str env (dec d)) (pattern) (- (.nextInt random 5) 1)))
             (list* (pick '[+ - max min]) (repeatedly (+ 20 (.nextInt random 40)) #(expr :int env 0)))
             (list 'get (list 'same {:a (n)}) :a 0) (list 'count (list (pick '[set/union set/intersection set/difference]) (group env d) (group env d)))
             (list 'count (list 'set/map-invert (expr :map env (dec d))))
             (flow env d (fn [xf] (list 'transduce xf (pick '[+ max (completing +) (completing - inc)]) (n) (expr :vec env (dec d)))))
             (flow env d (fn [xf] (list 'transduce xf (pick '[+ * (fn ([] 1) ([a] (- a)) ([a x] (if (> x 3) (reduced a) (+ a x))))]) (expr :vec env (dec d)))))
             (list 'reduce (list 'fn '[a x] (list 'if (list '> 'x (.nextInt random 6)) '(reduced a) '(+ a x))) (n) (if (chance 2) (list 'concat (expr :vec env (dec d)) '(range)) (expr :vec env (dec d))))
             (let [go (gensym "go") i (gensym "i") acc (gensym "acc")]
               (list (list 'fn go [i acc] (list 'if (list '< i 1) acc (list go (list 'dec i) (expr :int (assoc env i :int acc :int) (dec d))))) (.nextInt random 4) (n)))
             (list 'get (expr :vec env (dec d)) (.nextInt random 4) (n))
             (list 'get (expr :map env (dec d)) (pick [:a :b :c]) (n))
             (let [i (gensym "i") acc (gensym "acc")]
               (list 'loop [i 0 acc (list 'same (n))]
                     (list 'if (list '< i (.nextInt random 4)) (list 'recur (list 'inc i) (expr :int (assoc env i :int acc :int) (dec d))) acc)))))))

(defn truth [env d]
  (if (zero? d)
    (plain (chance 2))
    (let [n #(expr :int env (dec d)) b #(expr :bool env (dec d)) x #(expr (pick [:int :str :vec :map :key]) env (dec d))]
      (one-of (list (pick '[< > <= >= = not=]) (n) (n) (n)) (list 'contains? (list 'set (expr :vec env (dec d))) (n)) (list '= (list 'set (expr :vec env (dec d))) #{(n)})
             (list (pick '[even? odd? zero? pos? neg?]) (n)) (list (pick '[every? not-any?]) (pick '[even? pos? (complement odd?) #{1 2 3}]) (expr :vec env (dec d)))
             (list '= (list 'some (pick '[#{1 2 3} (fn [x] (if (pos? x) x))]) (expr :vec env (dec d))) (n)) (list (pick '[some? number? int? vector? coll? true?]) (list 'same (x)))
             (list (pick '[str/includes? str/starts-with? str/ends-with?]) (expr :str env (dec d)) (expr :str env (dec d))) (list 'str/blank? (expr :str env (dec d)))
             (list (pick '[< > <= >=]) (n) (n)) (list '= (n) (n)) (list 'not= (n) (n)) (list 'not (b))
             (list 'and (b) (b)) (list 'or (b) (b)) (list* (pick '[and or]) (repeatedly (+ 20 (.nextInt random 40)) #(expr :bool env 0)))
             (list '= (list 'same (x)) (list 'same (x)))
             (list 'contains? (expr :map env (dec d)) (pick [:a :b :c])) (list (pick '[set/subset? set/superset?]) (group env d) (group env d))
             (list 'nil? (list 'same (x))) (list 'nil? (list 'get (list 'same (expr :map env (dec d))) :c))))))

(defn text [env d]
  (if (zero? d)
    (plain (pick ["" "a" "b c" "é\"" "$x" "{y}"]))
    (one-of (list 'str (expr :any env (dec d)) (expr :str env (dec d))) (list 'str (expr :int env (dec d)))
           (list 'pr-str (expr :any env (dec d)))
           (list 'format (pick ["%s" "%8s|" "%-4s|" "%.2s"]) (expr :any env (dec d))) (list 'format (pick ["%d" "%05d" "%,d" "%x" "%+d"]) (expr :int env (dec d)))
           (list (pick '[str/upper-case str/lower-case str/capitalize str/trim str/triml str/trimr str/reverse str/trim-newline]) (expr :str env (dec d)))
           (list 'str/join (pick ["" ", " 1]) (expr :vec env (dec d)))
           (list 'str/join "|" (list 'str/split (expr :str env (dec d)) (pattern)))
           (list (pick '[str/replace str/replace-first]) (expr :str env (dec d)) (if (chance 3) (pick ["a" "" "b c"]) (pattern)) (pick ["" "x" "-é"])))))

(defn group
  "A set of numbers for `clojure.set`, which also takes a vector and `nil`."
  [env d]
  (let [xs (expr :vec env (dec d))] (one-of (list 'set xs) (list 'set xs) xs nil)))

(defn endless
  "A sequence of numbers with no end. Its functions never fail, because Clojure can run them for some more items than it gives."
  [env d]
  (if (zero? d)
    (one-of '(range) (list 'iterate (pick '[inc dec (fn [x] (rem (* x 3) 7))]) (- (.nextInt random 9) 4)) (list 'cycle [1 (.nextInt random 9)]) (list 'repeat (.nextInt random 9)))
    (let [e #(endless env (dec d))]
      (one-of (list 'map (pick '[inc - (partial * 2) (fn [x] (- x 3))]) (e)) (list 'map '+ (e) (e)) (list 'concat (expr :vec env (dec d)) (e)) (list 'cons (.nextInt random 9) (e))
             (list 'rest (e)) (list 'drop (.nextInt random 4) (e)) (list 'map-indexed '- (e)) (list 'interpose 0 (e)) (list 'interleave (e) (e)) (list 'mapcat '(fn [x] [x (- x)]) (e))
             (list 'for ['x (e) :when '(int? x) 'y (pick '[[x] [x (- x)] (range 2) (take-while neg? (iterate inc -3))]) :let '[z (- x y)]] (pick '[z (* 2 z)])) (list 'for ['x '[1 2] 'y (e)] '(- y x))
             (list 'lazy-cat (expr :vec env (dec d)) (e)) (list 'map 'first (list 'partition 2 (e))) (list 'filter (pick '[int? (complement nil?)]) (e))
             (list (list 'fn 'walk ['xs] '(lazy-seq (cons (first xs) (walk (rest (rest xs)))))) (e))))))

(defn walk
  "A `for` whose first list is `xs`, with some more parts after it."
  [env d xs]
  (loop [env env parts [] from xs n (.nextInt random 4)]
    (let [x (gensym "x") env (if from (assoc env x :int) env) parts (if from (conj parts x from) parts) part #(expr % env (max 0 (- d 2)))]
      (if (zero? n)
        (list 'for parts (part :int))
        (one-of (recur env (conj parts :when (part :bool)) nil (dec n))
                (recur env (conj parts :while (part :bool)) nil (dec n))
                (recur env parts (part :vec) (dec n))
                (let [y (gensym "y")] (recur (assoc env y :int) (conj parts :let [y (part :int)]) nil (dec n)))
                (let [i (gensym "i")] (recur (assoc env i :int) (conj parts i (pick '[(range) (iterate dec 2) (iterate inc -2)]) :while (list '< (list '* i i) (.nextInt random 9))) nil (dec n))))))))

(defn late
  "A lazy sequence of numbers that ends."
  [env d]
  (one-of (list 'take-while (list 'fn ['x] (list '< 'x (.nextInt random 6))) '(range)) (list 'remove (pick '[even? #{1 2}]) (list 'take-while (list 'fn ['x] (list '< 'x (.nextInt random 9))) '(iterate inc -2)))
         (list 'map '(fn [i x] (+ i x)) (endless env (max 0 (dec d))) (expr :vec env (max 0 (dec d))))
         (list 'lazy-seq (expr :vec env (max 0 (dec d))))
         (walk env d (list 'take-while (list 'fn ['x] (list '< 'x (.nextInt random 6))) '(range)))))

(defn steps
  "A transducer whose items are numbers again."
  [env d]
  (let [x (gensym "x") inner (assoc env x :int) f (fn [kind] (list 'fn [x] (expr kind inner (max 0 (dec d))))) n #(- (.nextInt random 5) 1)]
    (if (or (zero? d) (chance 3))
      (one-of (list 'map (f :int)) (list 'filter (f :bool)) (list 'remove (f :bool)) (list 'map (pick '[inc - (partial * 2) {1 2, 2 3, 3 4}])) (list (pick '[take-while drop-while]) (f :bool))
              (list 'take (n)) (list 'drop (n)) (list 'keep (pick '[#{1 2 3} (fn [x] (if (even? x) (- x) nil))])) (list 'mapcat (list 'fn [x] [x (expr :int inner (max 0 (dec d)))]))
              (list 'map-indexed '(fn [i x] (- x i))) (list 'keep-indexed '(fn [i x] (if (odd? i) x nil))) '(distinct) '(dedupe) (list 'interpose (n)) (list 'take-nth (inc (.nextInt random 3)))
              (list 'halt-when (f :bool)) (list 'halt-when (f :bool) (pick '[nil (fn [r x] r) (fn [_ x] [x]) (fn [r x] (if (vector? r) (conj r x) x))]))
              (list 'replace {1 5, 2 1}) (list 'comp (list 'partition-all (pick [1 2 3 9])) (pick '[cat (map count) (map first) (mapcat reverse)]))
              (list 'comp (list 'partition-by (pick '[even? pos? (fn [x] (quot x 2))])) (pick '[cat (map count) (map last)])))
      (list* 'comp (repeatedly (inc (.nextInt random 3)) #(steps env (dec d)))))))

(defn flow
  "A call of a transducer for a vector of numbers. The steps stand in the call, or some of them are function values."
  [env d call]
  (let [xf (steps env (dec d)) name (gensym "xf")]
    (one-of (call xf) (call xf) (list 'let [name xf] (call name)) (list 'let [name xf] (call (list 'comp name (steps env (dec d))))) (call (list 'comp 'twice xf)))))

(defn numbers [env d]
  (if (zero? d)
    (plain (vec (repeatedly (inc (.nextInt random 3)) #(- (.nextInt random 9) 4))))
    (let [v #(expr :vec env (dec d)) x (gensym "x") inner (assoc env x :int)]
      (one-of (list 'conj (list 'vec (v)) (expr :int env (dec d)))
             (list 'vec (list 'map (list 'fn [x] (expr :int inner (dec d))) (v)))
             (list 'vec (list 'filter (list 'fn [x] (expr :bool inner (dec d))) (v)))
             (list 'vec (list 'map (pick '[inc dec (partial + 2) (comp inc dec)]) (v)))
             (list 'vec (list (pick '[take drop take-last drop-last]) (- (.nextInt random 5) 1) (v))) (list 'vec (list (pick '[sort reverse distinct flatten]) (v)))
             (list 'vec (list 'sort (pick '[> < (fn [a b] (< a b)) (fn [a b] (compare b a))]) (v))) (list 'vec (list 'sort-by '- (v))) (list 'vec (list (pick '[remove take-while drop-while filterv]) (pick '[even? pos? #{1 2}]) (v)))
             (list 'into (list 'vec (v)) (v)) (list 'mapv '+ (v) (v)) (list 'vec (list 'mapcat (list 'fn [x] [x (expr :int inner (dec d))]) (v)))
             (list 'vec (list 'range (- (.nextInt random 9) 2) (.nextInt random 9) (inc (.nextInt random 3)))) (list 'vec (list 'interleave (v) (v)))
             (list 'vec (list 'for [x (v) :when (expr :bool inner (dec d)) :let [(gensym "y") x]] (expr :int inner (dec d)))) (list 'vec (walk env d (v))) (list 'vec (list 'map-indexed '(fn [i x] (- x i)) (v)))
             (list 'vec (list 'apply 'concat (list 'partition-by (pick '[even? pos?]) (v)))) (list 'vec (list 'keep '#{1 2 3} (v))) (list 'vec (list 'sort-by '(juxt even? -) (v)))
             (list 'vec (list 'take (.nextInt random 6) (endless env (dec d)))) (list 'vec (late env d)) (list 'let ['[a b & more] (endless env (dec d))] '[a b (first more)])
             (list 'vec (list (pick '[map filter keep]) (pick '[inc even? #{1 2 3}]) (late env d))) (list 'vec (list (pick '[rest reverse sort distinct]) (late env d)))
             (list 'assoc (list 'vec (list 'same (v))) 0 (expr :int env (dec d)))
             ;; A loop that reads one collection by place, and puts its items into another one.
             (let [xs (gensym "xs") i (gensym "i") out (gensym "out") inner (assoc env xs :vec i :int out :vec)]
               (list 'let [xs (list 'vec (v))]
                     (list 'loop [i 0 out (list 'vec (v))]
                           (list 'if (list '< i (list 'count xs)) (list 'recur (list 'inc i) (list 'conj out (one-of (list 'nth xs i) (expr :int inner (dec d))))) out))))
             (list 'vec (list 'sort (list (pick '[set/union set/intersection set/difference]) (group env d) (group env d)))) (list 'vec (list 'sort (list 'set/select 'even? (list 'set (v)))))
             (list 'vec (list 'remove 'nil? (list 'nth (list 'data/diff (v) (v)) (.nextInt random 3))))
             (flow env d (fn [xf] (list 'into (v) xf (v)))) (flow env d (fn [xf] (list 'into [] xf (v)))) (flow env d (fn [xf] (list 'vec (list 'sequence xf (v)))))
             ;; Without the first `take`, a `filter` could look for its next item for ever.
             (flow env d (fn [xf] (list 'into [] (list 'comp '(take 9) xf (list 'take (inc (.nextInt random 4)))) (endless env (dec d)))))
             (list 'vec (list 'take 3 (list 'sequence (list 'comp '(map inc) (pick '[(interpose 0) (partition-all 2) (mapcat (fn [x] [x x]))])) (endless env (dec d)))))
             (flow env d (fn [xf] (list 'transduce xf (pick '[conj (completing conj) (completing conj pop) (fn ([a] (conj a 0)) ([a x] (if (= x 2) (reduced a) (conj a x))))]) (v) (v))))
             (vec (repeatedly (inc (.nextInt random 3)) #(expr :int env (dec d))))))))

(defn table [env d]
  (if (zero? d)
    (plain (into {} (map (fn [k] [k (.nextInt random 9)]) (pick [[:a] [:a :b] [:b :c]]))))
    (let [m #(expr :map env (dec d))]
      (one-of (list 'assoc (list 'same (m)) (pick [:a :b :c]) (expr :int env (dec d)))
             (list 'dissoc (list 'same (m)) (pick [:a :b :c]))
             (list 'merge (m) (m)) (list 'merge-with (pick '[+ - max]) (m) (m)) (list 'update (list 'same (m)) (pick [:a :b :c]) '(fnil + 5) (expr :int env (dec d)))
             ;; The function can have an `update` of its own.
             (let [x (gensym "x")] (list 'update (list 'same (m)) (pick [:a :b]) (list 'fn [x] (expr :int (assoc env x :int) (dec d)))))
             (list 'update (list 'same (m)) (pick [:a :b]) (pick ['(partial + 2) '(comp - inc)]))
             (list 'update (list 'same (m)) (pick [:a :b]) (list 'fn '[_] (list 'get (list 'update (list 'same (m)) (pick [:a :b]) (pick '[inc - (partial * 3)])) (pick [:a :b]))))
             (list 'select-keys (list 'same (m)) [:a (pick [:b :c])]) (list 'zipmap [:a :b] (expr :vec env (dec d))) (list 'update-vals (m) (pick '[inc -]))
             (list 'set/rename-keys (m) {:a (pick [:a :b :z]) (pick [:b :c]) (pick [:a :c])}) (list 'walk/keywordize-keys (list 'walk/stringify-keys (m)))
             (let [i (gensym "i") all (gensym "all") inner (assoc env i :int all :map)]
               (list 'loop [i 0 all (list 'same (m))]
                     (list 'if (list '< i 3) (list 'recur (list 'inc i) (list 'assoc all (list 'nth [:a :b :c] i) (expr :int inner (dec d)))) all)))
             (list 'merge {} (list 'nth (list 'data/diff (m) (m)) (.nextInt random 3)))
             (list 'cond-> (list 'same (m)) (expr :bool env (dec d)) (list 'assoc :b (expr :int env (dec d)))) (list 'into (m) [[:c (expr :int env (dec d))]])
             {(pick [:a :b]) (expr :int env (dec d)) :c (expr :int env (dec d))}))))

(defn value-with-methods
  "The answer of a method of a `reify`, whose code can use the locals around it."
  [kind env d]
  (let [other (pick [:int :str :bool :vec :map]) n (gensym "n") m (gensym "m") k (gensym "k") x #(expr kind % (dec d))]
    (one-of (list 'area (list 'reify 'Shape (list 'area '[_] (x env))))
            (list 'let [n (expr other env (dec d)) m (list 'reify 'Shape (list 'area '[_] (x (assoc env n other))))] (list 'area m))
            (list 'area (list 'scale (list 'reify 'Shape (list 'scale ['_ n] (list 'reify 'Shape (list 'area '[_] (x (assoc env n other)))))) (expr other env (dec d))))
            (list 'scale (list 'reify 'Shape (list 'scale [m n k] (list 'if (list '< n 1) k (list 'recur (list 'dec n) (x (assoc env n :int k kind))))) (list 'area [m] 1)) (.nextInt random 4) (x env))
            (list 'scale (list 'reify 'Shape (list 'scale [m {:keys [n] :or {n (expr other env (dec d))}}] (x (assoc env n other)))) {})
            (list 'first (list 'map 'area (list 'map (list 'fn [n] (list 'reify 'Shape (list 'area '[_] (x (assoc env n :int))))) (expr :vec env (dec d))))))))

(defn from-a-record
  "What a library makes of a record. Its type has another name in Clojure, so the answer shows only what is in it."
  [env d]
  (let [n (gensym "n") x #(expr (pick [:int :str :vec :map]) env (dec d)) row #(list '->Row (x) (x))]
    (one-of (list 'into {} (list (pick '[walk/postwalk walk/prewalk]) (list 'fn [n] (list 'if (list 'int? n) (list 'inc n) n)) (row)))
            (list 'into {} (list (pick '[walk/postwalk-replace walk/prewalk-replace]) {1 2, 0 1, "a" :a} (row)))
            (list 'walk/stringify-keys (row)) (list 'set/rename-keys (list 'into {} (row)) {:a :c})
            (let [r (row)] (list 'let [n (row)] {:a (list 'count (list 'set/union #{n} (list 'set [r n]))) :b (list 'count (list 'set/join #{n} #{n})) :c (list 'mapv 'nil? (list 'data/diff n r))}))
            {:a (list 'set/rename (list 'set/project (list 'set [(row)]) [:a]) {:a :b})})))

(defn any-kind [kind env d]
  (let [x #(expr kind env (dec d)) n (gensym "n") e (gensym "e") other (pick [:int :str :bool :vec :map])]
    (if (and (not inside?) (chance 12)) (if (and (= kind :map) (chance 2)) (from-a-record env d) (value-with-methods kind env d))
     (one-of (list 'if (expr :bool env (dec d)) (x) (x))
           (list 'let [n (expr other env (dec d))] (expr kind (assoc env n other) (dec d)))
           (let [a (gensym "a") b (gensym "b") m (gensym "m") inner (assoc env a :int b :int m :map)]
             (list 'let [(pick [{:keys [a b] :or {a (.nextInt random 9) b 1} :as m} {a :a b :b :or {b (.nextInt random 9) a 2} :as m}])
                         (list 'same {(keyword (str (if (chance 2) a "z"))) 5 (pick [:a :c]) (expr :int env (dec d))})]
                   (expr kind inner (dec d))))
           (let [a (gensym "a") all (gensym "all")]
             (list 'let [[a :as all] (list 'same [(expr :int env (dec d)) 2])] (expr kind (assoc env a :int all :vec) (dec d))))
           (list 'do (expr other env (dec d)) (x))
           (list 'if-not (expr :bool env (dec d)) (x) (x)) (list 'if-some [n (list 'same (expr other env (dec d)))] (expr kind (assoc env n other) (dec d)) (x))
           (list 'some-> (list 'same {:a {:b (x)}}) :a :b) (list 'as-> (expr other env (dec d)) n (expr kind (assoc env n other) (dec d)))
           (list 'condp '= (list 'same (expr :int env (dec d))) 0 (x) 1 (x) (x)) (list (list 'constantly (x)) 1)
           (list 'cond (expr :bool env (dec d)) (x) :else (x))
           (list 'when-let [n (list 'same (expr other env (dec d)))] (expr kind (assoc env n other) (dec d)))
           (list 'case (list 'same (expr :int env (dec d))) 0 (x) (list 1 2) (x) (x))
           (list '-> (x) (list 'same))
           (list (list 'fn [n] (expr kind (assoc env n other) (dec d))) (expr other env (dec d)))
           ;; More than one list of parameters, with a `recur` or a call to another list.
           (let [m (gensym "m") f (gensym "f")]
             (list (list 'fn (list [n] (expr kind (assoc env n other) (dec d))) (list [n m] (expr kind (assoc env n other m :int) (dec d))) (list [n m '& '_] (x)))
                   (expr other env (dec d)) (expr :int env (dec d))))
           (let [f (gensym "f") i (gensym "i") acc (gensym "acc")]
             (list 'let [f (list 'fn f (list [i] (list f i (x))) (list [i acc] (list 'if (list '< i 1) acc (list (pick ['recur f]) (list 'dec i) (expr kind (assoc env i :int acc kind) (dec d))))))]
                   (list f (.nextInt random 4))))
           (let [f (gensym "f") g (gensym "g") i (gensym "i") acc (gensym "acc") inner (assoc env i :int acc kind)
                 one (fn [own other] (list own [i acc] (list 'if (list '< i 1) acc (list other (list 'dec i) (expr kind inner (dec d))))))]
             (list 'letfn [(one f g) (one g (pick [f g]))] (list f (.nextInt random 4) (x))))
           (list 'doto (x) (list 'vector 1)) (list 'edn/read-string (list 'pr-str (x)))
           ;; `prewalk` never ends when a number becomes a collection with a number in it.
           (let [walk (pick '[walk/postwalk walk/prewalk]) new (expr :int (assoc env n :int) (dec d))]
             (list walk (list 'fn [n] (list 'if (list 'int? n) (if (= walk 'walk/prewalk) (list 'let [e new] (list 'if (list 'coll? e) n e)) new) n)) (x)))
           (list (pick '[walk/postwalk-replace walk/prewalk-replace]) {1 2, 0 1} (x))
           (list 'try (x) (list 'catch 'Exception e (x)))
           ;; A `throw` in the place of a value
           (let [thrown (list 'throw (list 'ex-info "no" {:n (expr :int env (dec d))}))]
             (list 'try (list (pick '[vector str list =]) (one-of (list 'let [n (if (chance 2) thrown (x))] [n (x) thrown]) [(x) thrown] (list 'str (x) thrown) {:a (x) :b thrown}) (x)) (list 'catch 'Exception e (x))))
           (list 'try (list 'if (expr :bool env (dec d)) (list 'throw (list 'ex-info "no" {:n (expr :int env (dec d))})) (x))
                 (list 'catch 'Exception e (x)) (list 'finally nil))))))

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

(def twice "A transducer of the user." "(defn twice [rf] (fn ([] (rf)) ([a] (rf a)) ([a x] (let [b (rf a x)] (if (reduced? b) b (rf b x))))))")

(def shape "A protocol for `reify`." "(defprotocol Shape (area [this]) (scale [this n] [this n m]))")
(def row "(defrecord Row [a b])")

(def exprs (if file
             ;; The text of a Blood function has no protocols.
             (vec (if inside? (remove (fn [x] (some '#{area scale reify ->Row} (tree-seq coll? seq x))) file) file))
             (vec (repeatedly total #(expr :any {} (inc (.nextInt random 5)))))))
(def total (count exprs))

(defn in-clojure [x]
  (binding [*ns* (create-ns 'random.clojure)]
    (refer-clojure)
    (require '[clojure.string :as str] '[clojure.set :as set] '[clojure.walk :as walk] '[clojure.data :as data] '[clojure.math :as math] '[clojure.edn :as edn])
    (eval '(defn same [x] x))
    (eval (read-string twice))
    (eval (read-string shape))
    (eval (read-string row))
    (try (let [out (eval x)] (if (seq? out) (vec out) out))
         (catch Exception _ :failed)
         ;; A `reify` without the method.
         (catch AbstractMethodError _ :failed)
         (catch StackOverflowError _ :failed))))

(def folder (.toFile (java.nio.file.Files/createTempDirectory "bloonk-random" (make-array java.nio.file.attribute.FileAttribute 0))))

(defn in-bloonk [xs]
  (let [file (io/file folder "random.bloonk")
        code (map-indexed (fn [i x] (str "(defn e" i " []\n  " (pr-str x) ")\n")) xs)
        lines (map (fn [i] (str "  (println (pr-str (try (e" i ") (catch Exception _ :failed))))\n")) (range (count xs)))]
    (spit (io/file folder "package.blood") "Package { name: \"random\" }")
    (spit file (str "(ns random.main (:require [clojure.string :as str] [clojure.set :as set] [clojure.walk :as walk] [clojure.data :as data] [clojure.math :as math] [clojure.edn :as edn]))\n(defn same [x] x)\n" twice "\n" shape "\n" row "\n" (str/join code) "(defn main []\n" (str/join lines) ")\n"))
    (sh bloonk "run" (.getPath file))))

(defn on-the-page [xs]
  (let [line (fn [x] (pr-str (list 'try x '(catch Exception _ :failed))))]
    (update (sh bloonk "repl" :in (str/join "\n" (list* "(require '[clojure.string :as str] '[clojure.set :as set] '[clojure.walk :as walk] '[clojure.data :as data] '[clojure.math :as math] '[clojure.edn :as edn])" "(defn same [x] x)" twice shape row (map line xs)))) :out str/replace-first "nil\n#'user/same\n#'user/twice\n#'user/Shape\n#'user/Row\n" "")))

(def too-deep (atom #{}))

(defn inside
  "Each expression is the text of a function in a Blood file, and Blood runs the compiler of Bloonk during its build."
  [xs]
  (let [code (fn [i x] (str "/// (defn same [x] x)\n/// " twice "\n/// (if (= 0 1) (throw (ex-info \"never\" {})) " (pr-str x) ")\n@derive(bloonk.Code)\n"
                            "fn e" i "() -> bloonk.data.Val fails { bloonk.data.Bad } { e" i "_code()? }\n\n"))
        line (fn [i] (str "    shown(try e" i "())?\n"))]
    (.mkdirs (io/file folder "app"))
    (sh "./package.sh" (str folder "/lib"))
    (spit (io/file folder "workspace.blood") "Workspace { members: [\"app\", \"lib\"] }")
    (spit (io/file folder "app/package.blood") "Package {\n    name: \"app\"\n    deps: [Dep { name: \"bloonk\" }]\n}\n")
    (spit (io/file folder "app/main.blood")
          (str "namespace app\n\n" (str/join (map-indexed (fn [i x] (code i (if (@too-deep i) nil x))) xs))
               "fn shown(r: Result<bloonk.data.Val, bloonk.data.Bad>) needs { std.sys.Stdio } fails { std.sys.IoError } {\n"
               "    std.sys.Stdio.write_out(\"${match r { .Ok(v) => bloonk.data.edn(v), .Err(_) => \":failed\" }}\\n\")?\n}\n\n"
               "pub fn main() needs { std.sys.Stdio } fails { std.sys.IoError } {\n" (str/join (map line (range (count xs)))) "}\n"))
    (let [{:keys [out err] :as done} (sh (str (System/getProperty "user.home") "/.blood/bin/blood") "run" "app.main" :dir folder)
          deep (map (comp parse-long second) (re-seq #"(?s)(?:too many brackets|nesting limit).*?\(Code_for_e(\d+)\)" (str out err)))]
      (if (or (empty? deep) (seq @too-deep)) done
          (do (swap! too-deep into deep) (inside xs))))))

(let [{:keys [exit out err]} ((cond (str/ends-with? bloonk "play.mjs") on-the-page inside? inside :else in-bloonk) exprs)
      want (mapv in-clojure exprs)
      got (if (zero? exit) (mapv edn/read-string (str/split-lines out)) [])
      wrong (when (zero? exit) (remove (fn [i] (or (@too-deep i) (= (want i) (get got i ::nothing)))) (range total)))]
  (when-not (zero? exit) (println "Bloonk refused the program in" (str folder)) (println out err))
  (doseq [i (take 5 wrong)]
    (println "seed" (first (rest *command-line-args*)) "number" i)
    (println "  " (pr-str (exprs i)))
    (println "   Clojure:" (pr-str (want i)) " Bloonk:" (pr-str (get got i ::nothing))))
  (println total "random programs," (count (filter #{:failed} want)) "of them fail," (count wrong) "are different" (if (seq @too-deep) (str "and " (count @too-deep) " too deep for a build of Blood") ""))
  (shutdown-agents)
  (System/exit (if (and (zero? exit) (empty? wrong)) 0 1)))
