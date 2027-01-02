;; Makes a random program: a list of forms.
;; A kind says what a value is: :int, :float, :str, :bool, :keys (a map with keywords), [:vec KIND], [:map KIND],
;; [:opt KIND], [:struct NAME], [:enum NAME], :fn (from a number to a number), :tiny (0 to 3),
;; :nat (a number that is never below 0) or :percent (a type with a rule). `c` has what the code at this place can use:
;; :env (name -> kind), :d (how deep it can go), :fx (:print, :notes, :pure, :tasks, or the name of a failure), :p (the program).

;; Some of them are words of Blood.
(def locals '[a b x y n m type move view in as first-one ok? service])
(def fields '[a b x y n type size first-name ok? in])

(defn type-of [kind]
  (case (if (vector? kind) (first kind) kind)
    (:int :tiny) 'i64, :float 'f64, :str 'str, :bool 'bool, (:keys :fn) 'bloonk.data.Val, :nat 'u64, :percent 'Percent
    :vec (list 'Vec (type-of (second kind)))
    :map (list 'Map 'str (type-of (second kind)))
    :opt (list 'Option (type-of (second kind)))
    (second kind)))

(defn kinds [p]
  (concat [:int :int :str :bool :float :keys [:vec :int] [:vec :str] [:map :int] [:opt :int] [:opt :str]]
          (for [e (:enums p)] [:enum (:name e)])
          (mapcat (fn [s] [[:struct (:name s)] [:vec [:struct (:name s)]]]) (:structs p))))

(defn field-kinds [p] (vec (concat (kinds p) [:nat :percent])))
(def exact "A literal needs a place with one of these types." #{:nat :percent})

(defn any-kinds "With functions, which only a local and a parameter can hold." [p] (conj (field-kinds p) :fn :fn))

(defn named [things n] (first (filter #(= n (:name %)) things)))
(defn deeper [c] (update c :d dec))
(defn with-names [c names kinds] (update c :env into (map vector names kinds)))
(defn without [c & fx] (update c :fx #(reduce disj % fx)))
(defn has? [c fx] (contains? (:fx c) fx))
(defn fresh-names [n pool] (vec (take n (mix pool))))

(declare gen)

(defn field-map [fields c]
  (into (array-map) (map (fn [[n kind]] [(keyword n) (gen kind c)]) (mix fields))))

(defn build-struct [n c] (list n (field-map (:fields (or (named (:structs (:p c)) n) (named (:failures (:p c)) n))) c)))

(defn build-enum [n c]
  (let [[variant fields] (pick (:variants (named (:enums (:p c)) n)))
        path (symbol (str n) (str variant))]
    (if (empty? fields) path (list path (field-map fields c)))))

(defn wrong
  "A value of another kind. It shows only when the program runs."
  [kind]
  (list 'same (pick (if (= :vec (first (if (vector? kind) kind [kind]))) [1 :a true 1.5] ["a" :a true nil {:a 1} [1] 7 1.5]))))

(defn leaf [kind c]
  (let [known (keep (fn [[n k]] (when (= k kind) n)) (:env c))]
    (cond
      (= kind :tiny) (below 4)
      ;; This shows the order of the steps.
      (and (= kind :int) (contains? (:fx c) :print) (chance 2)) (list 'said (leaf :int (update c :fx disj :print)))
      (and (:wrong (:p c)) (chance 40)) (wrong kind)
      (and (seq known) (not (chance 3))) (pick (vec known))
      :else
      (case (if (vector? kind) (first kind) kind)
        :int (- (below 20) 9)
        :float (pick [0.5 -1.25 3.0 0.0])
        :str (pick ["" "a" "b c" "é\"" "$x" "{y}"])
        :bool (chance 2)
        :nat (below 20)
        :percent (below 101)
        :fn (pick ['inc 'dec 'small '(partial + 2) '(comp inc -) (list 'fn '[k] (list '+ 'k (leaf :int (update c :fx disj :print))))])
        :keys (pick [{:a 1} {:a 2 :b 3} {:b 4 :c 5}])
        :vec (some-of 0 3 #(leaf (second kind) c))
        :map (into {} (map (fn [k] [k (leaf (second kind) c)]) (pick [[] ["a"] ["a" "b"]])))
        :opt (if (chance 3) 'Option/None (list 'Option/Some (leaf (second kind) c)))
        :struct (build-struct (second kind) (assoc c :d 0))
        :enum (build-enum (second kind) (assoc c :d 0))))))

(defn arm [pattern-names kinds kind c] (gen kind (deeper (with-names c pattern-names kinds))))

(defn on-enum
  "A `match` with an arm for each variant, or with `_` at the end."
  [n kind c]
  (let [variants (mix (:variants (named (:enums (:p c)) n)))
        some-variants (if (chance 3) (rest variants) variants)
        subject (gensym "e")]
    (list 'let [subject :- n (gen [:enum n] (deeper c))]
          (concat (list 'match subject)
                  (mapcat (fn [[variant fields]]
                            (let [path (symbol (str n) (str variant))]
                              (cond (empty? fields) [path (gen kind (deeper c))]
                                    (and (= 1 (count fields)) (chance 2))
                                    (let [x (pick locals)] [(list path x) (arm [x] (map second fields) kind c)])
                                    :else [(list path {:keys (mapv first fields)}) (arm (map first fields) (map second fields) kind c)])))
                          some-variants)
                  (when (< (count some-variants) (count variants)) ['_ (gen kind (deeper c))])))))

(defn typed-let [n kind value] (if (or (exact kind) (chance 2)) [n :- (type-of kind) value] [n value]))

(defn call [f c]
  (list* (:name f) (map (fn [kind] (gen kind (deeper c))) (:kinds f))))

(defn usable
  "The functions that give `kind`, and need no more than this place has."
  [kind c]
  (filter (fn [f] (and (= kind (:kind f)) (every? (:fx c) (:fx f)))) (:fns (:p c))))

(defn throw-one [c]
  (let [known (filter #(has? c (:name %)) (:failures (:p c)))]
    (if (and (seq known) (not (chance 3)))
      (list 'throw (build-struct (:name (pick (vec known))) (deeper c)))
      (list 'throw (list 'ex-info (pick ["no" "bad"]) {:n (gen :int (deeper c))})))))

(defn catching
  "A `try` whose body can fail with a type of this program."
  [kind c]
  (let [{:keys [name fields]} (pick (:failures (:p c)))
        inner (update c :fx conj name)
        names (mapv first fields)]
    (concat (list 'try (list 'if (gen :bool (deeper inner)) (list 'throw (build-struct name (deeper inner))) (gen kind (deeper inner)))
                  (list 'catch name {:keys names} (arm names (map second fields) kind c)))
            (when (chance 3) [(list 'catch 'Exception '_ (gen kind (deeper c)))])
            (when (and (has? c :print) (chance 2)) [(list 'finally (list 'println "finally"))]))))

(defn no-functions [c] (update c :env #(into {} (remove (fn [[_ k]] (= k :fn)) %))))
(defn in-task [c] (no-functions (without c :print :notes :tasks 'F0 'F1)))
(defn in-value "Inside a function value." [c] (without c :print :notes :pure :tasks 'F0 'F1))

(defn any-form [kind c]
  (let [x #(gen kind (deeper c))
        other (pick (any-kinds (:p c)))
        n (pick locals)
        value #(gen other (deeper c))
        inner #(gen kind (deeper (with-names c [n] [other])))
        structs (:structs (:p c))
        choices
        (concat
         [#(list 'if (gen :bool (deeper c)) (x) (x))
          #(list 'let (typed-let n other (value)) (inner))
          #(list 'cond (gen :bool (deeper c)) (x) (gen :bool (deeper c)) (x) :else (x))
          #(list 'case (gen :int (deeper c)) 0 (x) (list 1 2) (x) (x))
          #(list 'try (list 'if (gen :bool (deeper c)) (throw-one (update c :fx disj 'F0 'F1)) (x)) (list 'catch 'Exception '_ (x)))
          #(let [k (pick [:int :str])] (list 'if-let [n (gen [:opt k] (deeper c))] (gen kind (deeper (with-names c [n] [k]))) (x)))
          #(on-enum (:name (pick (:enums (:p c)))) kind c)
          #(catching kind c)
          #(list 'loop (into [n 0] (typed-let 'acc kind (gen kind (deeper (with-names c [n] [:int])))))
                 (list 'if (list '< n (inc (below 3)))
                       (list 'recur (list 'inc n) (let [again (gen kind (deeper (with-names c [n 'acc] [:int kind])))] (if (= kind :int) (list 'small again) again)))
                       'acc))
          #(list (list 'fn (pop (typed-let n other nil)) (gen kind (deeper (with-names (in-value c) [n] [other])))) (value))]
         (for [s structs]
           #(let [names (vec (take (inc (below 3)) (mix (:fields s))))]
              (list 'let [{:keys (mapv first names)} (gen [:struct (:name s)] (deeper c))]
                    (gen kind (deeper (with-names c (map first names) (map second names)))))))
         (for [s structs [f k] (:fields s) :when (= k kind)] #(list (keyword f) (gen [:struct (:name s)] (deeper c))))
         (for [f (usable kind c) _ [1 2]] #(call f c))
         (when (has? c :print)
           [#(list 'do (list 'println (pick ["one" "two" "three"]) (gen (pick [:int :str :bool]) (deeper c))) (x))
            #(list 'do (list 'doseq (into [n (gen [:vec :int] (deeper c))] (when (chance 2) [:while (gen :bool (deeper (with-names c [n] [:int])))])) (list 'println "item" (list 'small (gen :int (deeper (with-names c [n] [:int])))))) (x))
            #(list 'let (typed-let n other (value)) (list (pick '[defer defer errdefer]) (list 'println "end" (leaf :int (with-names c [n] [other])))) (inner))])
         (when (and (has? c :tasks) (not= kind :fn) (not (exact kind)))
           [#(let [t (in-task c)] (list 'let [['p 'q] (list 'pvalues (gen kind (deeper t)) (gen :int (deeper t)))] (gen kind (deeper (with-names c '[p q] [kind :int])))))
            #(list 'race (list 'do (list 'Thread/sleep 4000) (gen kind (deeper (in-task c)))) (gen kind (deeper (in-task c))))
            #(list 'try (list 'with-timeout 5 (list 'do (list 'Thread/sleep 4000) (gen kind (deeper (in-task c))))) (list 'catch 'std.tasks.Timeout '_ (x)))])
         (when (and (:layers (:p c)) (not (has? c :notes)) (not (:in-layer c)))
           (for [layer (:layers (:p c)) :when (every? (:fx c) (:needs layer))]
             #(list 'provide [(if (empty? (:kinds layer)) (:name layer) (call layer c))]
                    (gen kind (deeper (update c :fx conj (:gives layer))))))))]
    ((pick (vec choices)))))

(defn number [c]
  (let [n #(gen :int (deeper c))]
    ((pick [#(list (pick '[+ -]) (n) (n)) #(list 'small (list '* (n) (n))) #(list '- (n)) #(list (pick '[inc dec]) (n))
            #(list (pick '[quot rem mod]) (n) (pick [2 3 -3 7]))
            #(list 'count (gen (pick [[:vec :int] [:vec :str] [:map :int] :str :keys]) (deeper c)))
            #(list 'small (list 'reduce '+ 0 (gen [:vec :int] (deeper c))))
            #(let [[a b] (fresh-names 2 locals)]
               (list 'reduce (list 'fn [a b] (list 'small (gen :int (deeper (with-names (without c :tasks) [a b] [:int :int]))))) (n) (gen [:vec :int] (deeper c))))
            #(list 'get (gen [:vec :int] (deeper c)) (below 4) (n))
            #(list 'get (gen [:map :int] (deeper c)) (pick ["a" "b" "c"]) (n))
            #(list 'get (gen :keys (deeper c)) (pick [:a :b :c]) (n))
            #(list 'small (list (gen :fn (deeper c)) (n)))
            #(list 'small (list 'apply (pick '[+ -]) (n) (gen [:vec :int] (deeper c))))]))))

(defn truth [c]
  (let [b #(gen :bool (deeper c)) same-kind (pick (field-kinds (:p c))) k (pick [:int :float :nat])]
    ((pick [#(list (pick '[< > <= >=]) (gen k (deeper c)) (gen k (deeper c)))
            #(list (pick '[= not=]) (gen same-kind (deeper c)) (gen same-kind (deeper c)))
            #(list 'not (b)) #(list 'and (b) (b)) #(list 'or (b) (b))
            #(list 'contains? (gen [:map :int] (deeper c)) (pick ["a" "b"]))]))))

(defn collection [kind c]
  (let [item (second kind) v #(gen kind (deeper c)) n (pick locals)
        from (pick [:int :str])
        body (fn [k c] (gen k (deeper (with-names c [n] [from]))))]
    ((pick (cond-> [#(some-of 1 3 (fn [] (gen item (deeper c)))) #(list 'conj (v) (gen item (deeper c)))
                    #(list 'map (list 'fn [n] (body item (without c :tasks))) (gen [:vec from] (deeper c)))
                    #(list 'filter (list 'fn [n] (gen :bool (deeper (with-names (without c :tasks) [n] [item])))) (v))]
             (#{:int :str :bool} item) (conj #(let [inner (without c :tasks)]
                                                (list 'for [n (gen [:vec from] (deeper c)) (pick [:when :while]) (body :bool inner)] (body item inner))))
             (= item :int) (conj #(list 'map (gen :fn (deeper c)) (v)))
             (has? c :tasks) (conj #(list 'pmap (list 'fn [n] (body item (in-task c))) (gen [:vec from] (deeper c)))))))))

(defn special [kind c]
  (case (if (vector? kind) (first kind) kind)
    :int (number c)
    :bool (truth c)
    :float (list (pick '[+ - *]) (gen :float (deeper c)) (leaf :float (assoc c :env {})))
    :str (let [k (pick (vec (kinds (:p c))))]
           (if (chance 2) (list 'str (gen (pick [:int :str :bool]) (deeper c)) (gen :str (deeper c))) (list 'pr-str (gen k (deeper c)))))
    :nat ((pick [#(list '+ (gen :nat (deeper c)) (gen :nat (deeper c))) #(list '* 2 (gen :nat (deeper c)))
                 #(list (pick '[quot rem]) (gen :nat (deeper c)) (inc (below 5))) #(list '+ (gen :percent (deeper c)) (below 3))]))
    :percent (list 'Percent (list 'rem (gen :nat (deeper c)) 101))
    :keys ((pick [#(list 'assoc (gen :keys (deeper c)) (pick [:a :b :c]) (gen :int (deeper c)))
                  #(list 'dissoc (gen :keys (deeper c)) (pick [:a :b :c]))
                  #(array-map :b (gen :int (deeper c)) :a (gen :int (deeper c)))]))
    :vec (collection kind c)
    :map (if (chance 2) (list 'assoc (gen kind (deeper c)) (pick ["a" "b" "c"]) (gen (second kind) (deeper c)))
             (array-map "b" (gen (second kind) (deeper c)) "a" (gen (second kind) (deeper c))))
    :opt (if (chance 2) (list 'Option/Some (gen (second kind) (deeper c)))
             (list 'get (gen [:vec (second kind)] (deeper c)) (below 3)))
    :struct (let [s (named (:structs (:p c)) (second kind)) [f k] (pick (:fields s))]
              (if (chance 2) (build-struct (:name s) (deeper c)) (list 'assoc (gen kind (deeper c)) (keyword f) (gen k (deeper c)))))
    :enum (build-enum (second kind) (deeper c))
    :fn ((pick [#(let [n (pick locals)] (list 'fn [n] (gen :int (deeper (with-names (in-value c) [n] [:int])))))
                #(list 'comp (gen :fn (deeper c)) (gen :fn (deeper c)))
                #(let [[a b] (fresh-names 2 locals)]
                   (list 'partial (list 'fn [a b] (gen :int (deeper (with-names (in-value c) [a b] [:int :int])))) (gen :int (deeper c))))]))))

(defn gen [kind c]
  (cond
    (or (<= (:d c) 0) (= kind :tiny)) (leaf kind c)
    ;; Hides the type.
    (chance 12) (list 'same (gen kind (deeper c)))
    (chance 2) (any-form kind c)
    :else (special kind c)))

(defn some-fields [p low high]
  (let [names (fresh-names (+ low (below (inc (- high low)))) fields)]
    (mapv (fn [n] [n (pick (field-kinds p))]) names)))

(defn typed-names [names kinds] (vec (mapcat (fn [n k] [n :- (type-of k)]) names kinds)))
(defn field-names [fields] (typed-names (map first fields) (map second fields)))

(defn add-enum [p n]
  (let [variants (mapv (fn [v] [v (some-fields p 0 2)]) (pick '[[Red Blue] [One Two Three] [Some-Thing] [None Some]]))]
    (-> (update p :enums conj {:name n :variants variants})
        (update :forms conj (concat (list 'defenum n)
                                    (map (fn [[v fields]] (if (empty? fields) v (list v (field-names fields)))) variants)
                                    [{:derive '[Eq Show Data]}])))))

(defn add-struct [p part n low]
  (let [fields (some-fields p low 4)]
    (-> (update p part conj {:name n :fields fields})
        (update :forms conj (list 'defstruct n (field-names fields) {:derive '[Eq Show Data]})))))

(def needs {:print '[std.sys.Stdio] :notes '[Notes] :pure '[Pure] :tasks '[std.tasks.Tasks]})

(defn options [fx]
  (let [failures (concat (filter symbol? fx) (when (:print fx) '[std.sys.IoError]))]
    (cond-> {}
      (some needs fx) (assoc :needs (vec (mapcat needs fx)))
      (seq failures) (assoc :fails (vec failures)))))

(defn signature
  "Parameters and a result, each one with or without its type."
  [names kinds kind]
  (let [params (vec (mapcat (fn [n k] (if (or (exact k) (chance 2)) [n :- (type-of k)] [n])) names kinds))]
    (if (or (exact kind) (chance 2)) [params :- (type-of kind)] [params])))

(defn add-function [p n]
  (let [ks (some-of 0 3 #(pick (any-kinds p)))
        names (fresh-names (count ks) locals)
        kind (pick (any-kinds p))
        fx (set (filter (fn [_] (chance 2)) [:print :notes :pure :tasks 'F0 'F1]))
        c {:env (zipmap names ks) :d (inc (below 4)) :fx fx :p p}
        opts (options fx)]
    (-> (update p :fns conj {:name n :kinds ks :kind kind :fx fx})
        (update :forms conj (concat (list 'defn n) (signature names ks kind) (when (seq opts) [opts]) [(gen kind c)])))))

(defn some-fx [] (set (filter (fn [_] (chance 2)) [:print :notes :pure :tasks 'F0 'F1])))

(defn add-lists
  "A function with more than one list of parameters. The later ones can call the ones before them."
  [p n]
  (let [doc (when (chance 2) ["Says what it does."])
        [p lists] (reduce (fn [[p lists] i]
                            (let [ks (vec (repeatedly i #(pick (any-kinds p)))) names (fresh-names i locals) kind (pick (any-kinds p)) fx (some-fx)
                                  opts (options fx) c {:env (zipmap names ks) :d (inc (below 3)) :fx fx :p p}]
                              [(update p :fns conj {:name n :kinds ks :kind kind :fx fx})
                               (conj lists (concat (signature names ks kind) (when (seq opts) [opts]) [(gen kind c)]))]))
                          [p []] (sort (take (inc (below 3)) (mix [0 1 2 3]))))
        ;; The longest list again, with a `&` for more values. A call with fewer values goes to the list without it.
        [p lists] (if (chance 2)
                    [p lists]
                    (let [ks (:kinds (peek (:fns p))) names (fresh-names (count ks) locals) kind (pick (any-kinds p))
                          c {:env (zipmap names ks) :d 2 :fx #{} :p p}
                          [params & more] (signature names ks kind)]
                      [(update p :fns conj {:name n :kinds (conj ks :int :int) :kind kind :fx #{}})
                       (conj lists (concat [(conj params '& 'others)] more [(list 'if '(= 2 (count others)) (gen kind c) (gen kind c))]))]))]
    (update p :forms conj (concat (list 'defn n) doc (mix lists)))))

(def picks "For the kind of the first value: a function that picks the method, and what it can give."
  {:int [['(fn [x & _] (if (< x 0) :below (if (= x 0) "zero" [:above (< x 5)]))) [:below "zero" [:above true] [:above false]]]]
   :keys [['(fn [m & _] (get m :a)) [1 2 nil]] ['(fn [m & _] (contains? m :a)) [true false]]]
   :str [['(fn [s & _] s) ["" "a" "b c"]] ['(fn [s & _] (count s)) [0 1 3]]]})

(defn add-multi [p n]
  (let [first-kind (pick [:int :keys :str]) [f values] (pick (picks first-kind))
        ks (into [first-kind] (some-of 0 1 #(pick (any-kinds p))))
        kind (pick (any-kinds p)) fx (some-fx) opts (options fx)
        all-typed? (chance 2)
        method (fn [value]
                 (let [names (fresh-names (count ks) locals) c {:env (zipmap names ks) :d (inc (below 3)) :fx fx :p p}]
                   (concat (list 'defmethod n value)
                           (if all-typed? [(typed-names names ks) :- (type-of kind)] (signature names ks kind))
                           (when (seq opts) [opts]) [(gen kind c)])))
        methods (map method (drop (below 2) (mix (cond-> values (chance 2) (conj :default)))))]
    (-> (update p :forms conj (list 'defmulti n (if (and (= first-kind :keys) (= 1 (count ks)) (chance 2)) :a f)))
        (update :forms into methods)
        (update :fns conj {:name n :kinds ks :kind kind :fx fx}))))

(defn add-recursion
  "A function that calls itself as often as its first value says."
  [p n]
  (let [ks (some-of 1 2 #(pick (vec (kinds p))))
        names (fresh-names (count ks) locals)
        kind (pick (vec (kinds p)))
        c {:env (zipmap names ks) :d 2 :fx #{} :p p}]
    (-> (update p :fns conj {:name n :kinds (into [:tiny] ks) :kind kind :fx #{}})
        (update :forms conj (concat (list 'defn n) (signature (into ['left] names) (into [:tiny] ks) kind)
                                    [(list 'if '(< left 1) (gen kind c)
                                           (list 'let ['again (list* n '(dec left) (map #(gen % c) ks))]
                                                 (gen kind (with-names c ['again] [kind]))))])))))

(defn add-service
  "A service, with three layers for it. The first layer of `Notes` has a state, and the third layer needs `Pure`."
  [p n fx]
  (let [ops (mapv (fn [op] (let [ks (some-of 0 2 #(pick (vec (kinds p))))]
                             {:name op :kinds ks :names (fresh-names (count ks) locals) :kind (pick (vec (kinds p))) :fx (if (chance 4) #{'F0} #{})}))
                  (pick '[[look] [look keep-it] [move run-all size]]))
        body (fn [op env needs]
               (gen (:kind op) {:env (merge env (zipmap (:names op) (:kinds op))) :d (below 4) :fx (into (:fx op) needs) :p p :in-layer true}))
        layer (fn [layer-name ks state? layer-needs]
                (let [names (fresh-names (count ks) '[seed limit])
                      env (zipmap names ks)]
                  {:info {:name layer-name :kinds ks :gives fx :needs layer-needs}
                   :form (concat (list 'deflayer layer-name) (when (seq ks) [(typed-names names ks)]) [:- n]
                                 (when state? ['{:let [state (atom [])]}])
                                 (when (seq layer-needs) ['{:needs [Pure]}])
                                 (map (fn [op] (let [change (list 'swap! 'state 'conj (gen :int {:env (merge env (zipmap (:names op) (:kinds op))) :d 1 :fx #{} :p p :in-layer true}))]
                                                 (concat (list (:name op) (:names op)) (when state? [change])
                                                         [(if (and state? (= :int (:kind op))) (list 'count '(deref state)) (body op env layer-needs))])))
                                      (if (and (= fx :pure) (seq layer-needs)) (rest ops) ops))
                                 (when (and (= fx :pure) (seq layer-needs)) ['..]))}))
        fns (map (fn [op] {:name (symbol (str n) (str (:name op))) :kinds (:kinds op) :kind (:kind op) :fx (conj (:fx op) fx)}) ops)
        params #(some-of 1 2 (fn [] (pick [:int :str [:vec :int]])))
        layers [(layer (symbol (str n "-a")) [] (= fx :notes) nil) (layer (symbol (str n "-b")) (params) false nil)]
        ;; It can call the functions of `Pure`, so these must be known here.
        p (if (= fx :pure) (update p :fns into fns) p)
        layers (conj layers (layer (symbol (str n "-c")) (some-of 0 1 #(pick [:int :str])) false [:pure]))]
    (-> (update p :forms conj (concat (list 'defservice n)
                                      (map (fn [op] (concat (list (:name op)) (signature (:names op) (:kinds op) (:kind op)) (when (seq (:fx op)) [{:fails (vec (:fx op))}]))) ops)))
        (update :forms into (map :form layers))
        (update :layers into (map :info layers))
        (cond-> (= fx :notes) (update :fns into fns)))))

(defn extend-trait
  "The code of a trait for some types. A call of it needs a value whose type is known, so a function with types stands before each one."
  [p {:keys [name ops names kinds kind fx]} types first-number]
  (let [[a b] ops
        row {:fails (into '[bloonk.data.Bad] fx)}
        code (fn [f k] (list (symbol (clojure.core/name f)) (into ['self] names) (gen kind {:env (assoc (zipmap names kinds) 'self k) :d (inc (below 3)) :fx fx :p p})))
        calls (map-indexed (fn [i [f k]] {:name (symbol (str "f" (+ first-number i))) :op f :kinds (into [k] kinds) :kind kind :fx fx}) (for [f ops k types] [f k]))]
    (-> (update p :forms into (map (fn [k] (concat (list 'extend-type (type-of k) name (code a k)) (when (chance 2) [(code b k)]))) types))
        (update :forms into (map (fn [c] (list 'defn (:name c) (typed-names (into ['self] names) (:kinds c)) :- (type-of kind) row (list* (:op c) 'self names))) calls))
        (update :trait-calls into calls))))

(defn add-trait
  "A trait with default code for its second function."
  [p n [a b]]
  (let [all (vec (kinds p)) kinds (some-of 0 2 #(pick all))
        t {:name n :ops [a b] :names (fresh-names (count kinds) locals) :kinds kinds :kind (pick all) :fx (set (filter (fn [_] (chance 2)) '[F0 F1]))}
        head [(into ['self] (typed-names (:names t) kinds)) :- (type-of (:kind t)) {:fails (into '[bloonk.data.Bad] (:fx t))}]
        default (list 'let ['r (list* a 'self (:names t))]
                      (gen (:kind t) {:env (assoc (zipmap (:names t) kinds) 'r (:kind t)) :d 2 :fx (:fx t) :p p}))]
    (-> (update p :forms conj (list 'deftrait n (list* a head) (concat [b] head [default])))
        (extend-trait t [[:struct 'S0] [:enum 'E0] :int :str] 10)
        (assoc :trait t))))

(defn show-call
  "Prints what a call gives. Each failure has a name."
  [f p]
  (let [c {:env {} :d 1 :fx #{} :p p}
        one (fn [fx ok?] (let [l (pick (vec (filter #(and (= fx (:gives %)) (ok? %)) (:layers p))))] [l (if (empty? (:kinds l)) (:name l) (call l c))]))
        notes (when (contains? (:fx f) :notes) (one :notes some?))
        pure (when (or (contains? (:fx f) :pure) (seq (:needs (first notes)))) (one :pure some?))
        layers (vec (keep second (mix [notes pure])))
        shown (list 'pr-str (if (= :fn (:kind f)) (list 'small (list (call f c) (below 9))) (call f c)))
        inner (if (seq layers) (list 'provide layers shown) shown)
        ;; A layer around `Pure` needs another one below it.
        whole (if (seq (:needs (first pure))) (list 'provide [(second (one :pure (comp empty? :needs)))] inner) inner)]
    (list 'println (str (:name f))
          (concat (list 'try whole)
                  (for [{:keys [name fields]} (:failures p) :when (contains? (:fx f) name)]
                    (list 'catch name {:keys (mapv first fields)} (list 'pr-str (mapv first fields))))
                  [(list 'catch 'Exception '_ ":failed")]))))

(def start
  '[(defn same [x] x)
    (defn small [n :- i64] :- i64 (rem n 1000))
    (defn said [n :- i64] :- i64 {:needs [std.sys.Stdio] :fails [std.sys.IoError]} (println "said" n) n)
    (deftype Percent :- u64 (<= % 100) {:derive [Data]})])

(defn seen-as-prev
  "The parts of a program that another file can use, with `prev/` before each name."
  [p]
  (let [own (set (map :name (mapcat p [:enums :structs])))
        prev #(symbol "prev" (str %))
        kind (fn kind [k] (if (vector? k) (update k 1 #(cond (own %) (prev %) (vector? %) (kind %) :else %)) k))
        typed (fn [fields] (mapv (fn [[n k]] [n (kind k)]) fields))]
    {:trait-before (-> (:trait p) (update :name prev) (update :ops #(mapv prev %)) (update :kinds #(mapv kind %)) (update :kind kind) (assoc :fx (:fx (:trait p))))
     :enums (mapv (fn [e] {:name (prev (:name e)) :variants (mapv (fn [[v fields]] [v (typed fields)]) (:variants e))}) (:enums p))
     :structs (mapv (fn [s] {:name (prev (:name s)) :fields (typed (:fields s))}) (:structs p))
     :fns (vec (for [f (:fns p) :when (and (nil? (namespace (:name f))) (every? #{:print :tasks} (:fx f)))]
                 (assoc f :name (prev (:name f)) :kinds (mapv kind (:kinds f)) :kind (kind (:kind f)))))}))

(defn program
  "With `before`, the program uses the types and the functions of that one too."
  [seed before]
  (binding [*random* (java.util.Random. seed)]
    ;; The first numbers of near seeds are alike.
    (dotimes [_ 9] (below 9))
    (let [p (-> (merge {:enums [] :structs [] :fns []} (when before (seen-as-prev before))
                       {:wrong (or (:wrong before) (chance 3)) :forms start :failures [] :layers [] :trait-calls []})
                (add-enum 'E0) (add-struct :structs 'S0 1) (add-enum 'E1) (add-struct :structs 'S1 1)
                (add-struct :failures 'F0 1) (add-struct :failures 'F1 1)
                (add-service 'Pure :pure) (add-service 'Notes :notes) (add-recursion 'again-0) (add-recursion 'again-1))
          p (reduce (fn [p [add n]] (add p n)) p [[add-function 'f0] [add-function 'f1] [add-lists 'f2] [add-multi 'f3] [add-function 'f4] [add-lists 'f5] [add-multi 'f6] [add-function 'f7]])
          calls (vec (for [f (:fns p) :when (or (nil? (namespace (:name f))) (= "prev" (namespace (:name f)))) _ [1 2]] (show-call f p)))
          ;; After all others, so that an old seed still gives its old program before this.
          p (add-trait p 'T0 '[rate rate-twice])
          p (if (and before (empty? (:fx (:trait-before p)))) (extend-trait p (:trait-before p) [:bool] 20) p)
          calls (into calls (for [f (:trait-calls p) _ [1 2]] (show-call f p)))]
      ;; Lazy parts must be made here, while there is a source of random numbers.
      (doto (update p :forms conj (concat '(defn run [] {:needs [std.sys.Stdio std.tasks.Tasks] :fails [std.sys.IoError]}) calls))
        pr-str))))
