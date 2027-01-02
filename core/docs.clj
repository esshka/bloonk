;; What `(doc map)` and an editor say about each name that every Bloonk file has. This file is the only place for these texts.
;; One map for each name. `:in` has the lists of parameters. `:try` is code that gives `:gives`, here and in Clojure.
;; `:use` is code that only shows how to write it, and no test runs it. The short names of libraries are the ones in `compiler/library.blood`. No `:ns` means `clojure.core`, and no `:kind` means `function`.
;; `test/docs.clj` finds a name with no text, a wrong list, and a wrong answer. After a change: runtime/embed.sh, and build again.

;; Numbers
{:name + :in [[] [x] [x y] [x y & more]] :doc "Adds numbers." :try (+ 1 2 3) :gives 6}
{:name - :in [[x] [x y] [x y & more]] :doc "Takes the other numbers away from the first one. With one number, gives it with the other sign." :try (- 10 1 2) :gives 7}
{:name * :in [[] [x] [x y] [x y & more]] :doc "Multiplies numbers." :try (* 2 3 4) :gives 24}
{:name / :in [[x y]] :doc "Divides numbers. There are no ratios: `(/ 7 2)` is a failure, so write one number as a float." :try (/ 7.0 2.0) :gives 3.5}
{:name quot :in [[x y]] :doc "Divides, and drops what is after the point." :try (quot 7 2) :gives 3}
{:name rem :in [[x y]] :doc "What is left after `quot`. It has the sign of `x`." :try (rem -7 2) :gives -1}
{:name mod :in [[x y]] :doc "What is left after a division. It has the sign of `y`." :try (mod -7 2) :gives 1}
{:name inc :in [[x]] :doc "Adds 1." :try (inc 4) :gives 5}
{:name dec :in [[x]] :doc "Takes 1 away." :try (dec 4) :gives 3}
{:name max :in [[x] [x y] [x y & more]] :doc "The biggest number." :try (max 3 9 4) :gives 9}
{:name min :in [[x] [x y] [x y & more]] :doc "The smallest number." :try (min 3 9 4) :gives 3}
{:name abs :in [[x]] :doc "The number with no minus sign." :try (abs -3) :gives 3}
{:name int :in [[x]] :doc "A whole number: drops what is after the point." :try (int 3.7) :gives 3}
{:name long :in [[x]] :doc "The same as `int`: a whole number." :try (long -3.7) :gives -3}
{:name double :in [[x]] :doc "The number as a float." :try (double 3) :gives 3.0}
{:name parse-long :in [[s]] :doc "The whole number in a text, or nil when the text is no whole number." :try [(parse-long "42") (parse-long "x")] :gives [42 nil]}
{:name parse-double :in [[s]] :doc "The float in a text, or nil when the text is no number." :try [(parse-double "2.5") (parse-double "x")] :gives [2.5 nil]}
{:name bit-and :in [[x y] [x y & more]] :doc "The bits that are 1 in all numbers." :try (bit-and 12 10) :gives 8}
{:name bit-or :in [[x y] [x y & more]] :doc "The bits that are 1 in one of the numbers or more." :try (bit-or 12 10) :gives 14}
{:name bit-xor :in [[x y] [x y & more]] :doc "The bits that are different." :try (bit-xor 12 10) :gives 6}
{:name bit-not :in [[x]] :doc "Changes each bit." :try (bit-not 5) :gives -6}
{:name bit-shift-left :in [[x n]] :doc "Moves the bits `n` places to the left." :try (bit-shift-left 1 4) :gives 16}
{:name bit-shift-right :in [[x n]] :doc "Moves the bits `n` places to the right. The sign stays." :try (bit-shift-right 16 2) :gives 4}

;; Comparisons and logic
{:name = :in [[x] [x y] [x y & more]] :doc "True when all values are equal. A vector and a list with the same items are equal." :try (= [1 2] (list 1 2)) :gives true}
{:name not= :in [[x] [x y] [x y & more]] :doc "True when the values are not all equal." :try (not= 1 2) :gives true}
{:name == :in [[x] [x y] [x y & more]] :doc "True when all numbers are equal, also a whole number and a float." :try [(== 1 1.0) (= 1 1.0)] :gives [true false]}
{:name < :in [[x] [x y] [x y & more]] :doc "True when each number is smaller than the next one." :try (< 1 2 3) :gives true}
{:name > :in [[x] [x y] [x y & more]] :doc "True when each number is bigger than the next one." :try (> 3 2 2) :gives false}
{:name <= :in [[x] [x y] [x y & more]] :doc "True when no number is bigger than the next one." :try (<= 1 2 2) :gives true}
{:name >= :in [[x] [x y] [x y & more]] :doc "True when no number is smaller than the next one." :try (>= 3 2 2) :gives true}
{:name compare :in [[x y]] :doc "A number below 0 when `x` comes before `y`, 0 when they are equal, and a number above 0 when it comes after." :try (compare 1 2) :gives -1}
{:name not :in [[x]] :doc "True for nil and false, and false for all other values." :try [(not nil) (not :a)] :gives [true false]}
{:name and :kind macro :in [[] [x] [x & more]] :doc "The first value that is nil or false, or the last value. It stops at that one." :try [(and :a :b) (and nil :b)] :gives [:b nil]}
{:name or :kind macro :in [[] [x] [x & more]] :doc "The first value that is not nil or false, or the last value. It stops at that one." :try [(or nil :b) (or nil false)] :gives [:b false]}
{:name boolean :in [[x]] :doc "False for nil and false, and true for all other values." :try (boolean 0) :gives true}
{:name identity :in [[x]] :doc "Gives back its value." :try (filter identity [1 nil 2]) :gives [1 2]}

;; Questions
{:name nil? :in [[x]] :doc "True for nil." :try (nil? nil) :gives true}
{:name some? :in [[x]] :doc "True for all values but nil." :try (some? false) :gives true}
{:name true? :in [[x]] :doc "True only for `true`." :try (true? 1) :gives false}
{:name false? :in [[x]] :doc "True only for `false`." :try (false? nil) :gives false}
{:name zero? :in [[x]] :doc "True for the number 0." :try (zero? 0) :gives true}
{:name pos? :in [[x]] :doc "True for a number above 0." :try (pos? 3) :gives true}
{:name neg? :in [[x]] :doc "True for a number below 0." :try (neg? 3) :gives false}
{:name even? :in [[n]] :doc "True for a whole number such as 0, 2 and 4." :try (filter even? [1 2 3 4]) :gives [2 4]}
{:name odd? :in [[n]] :doc "True for a whole number such as 1, 3 and 5." :try (filter odd? [1 2 3 4]) :gives [1 3]}
{:name number? :in [[x]] :doc "True for each number." :try (number? 1.5) :gives true}
{:name integer? :in [[x]] :doc "True for a whole number." :try (integer? 1.5) :gives false}
{:name int? :in [[x]] :doc "True for a whole number." :try (int? 1) :gives true}
{:name float? :in [[x]] :doc "True for a number with a point." :try (float? 1.0) :gives true}
{:name string? :in [[x]] :doc "True for a text." :try (string? "a") :gives true}
{:name keyword? :in [[x]] :doc "True for a keyword." :try (keyword? :a) :gives true}
{:name symbol? :in [[x]] :doc "True for a symbol, which is a name in code." :try (symbol? 'a) :gives true}
{:name map? :in [[x]] :doc "True for a map, and for a record." :try (map? {:a 1}) :gives true}
{:name vector? :in [[x]] :doc "True for a vector." :try (vector? [1]) :gives true}
{:name set? :in [[x]] :doc "True for a set." :try (set? #{1}) :gives true}
{:name seq? :in [[x]] :doc "True for a list and for a lazy sequence, but not for a vector." :try [(seq? '(1)) (seq? [1])] :gives [true false]}
{:name list? :in [[x]] :doc "True for a list, but not for a vector or a lazy sequence." :try [(list? '(1)) (list? [1])] :gives [true false]}
{:name coll? :in [[x]] :doc "True for a vector, a list, a map, a set, a record and a lazy sequence." :try (coll? {}) :gives true}
{:name sequential? :in [[x]] :doc "True for a vector, a list and a lazy sequence." :try (sequential? #{1}) :gives false}
{:name record? :in [[x]] :doc "True for a value of a `defrecord`." :try (record? {:a 1}) :gives false}
{:name fn? :in [[x]] :doc "True for a function." :try (fn? inc) :gives true}
{:name ifn? :in [[x]] :doc "True for all that you can call: a function, a keyword, a map, a set, a vector." :try (ifn? :a) :gives true}
{:name instance? :in [[type x]] :doc "True when the value has this type, such as a record or `String`." :try (instance? String "a") :gives true}
{:name satisfies? :in [[protocol x]] :doc "True when the protocol has methods for the type of the value, here or in another file of the program." :use (satisfies? Shape (->Circle 2))}
{:name contains? :in [[coll key]] :doc "True when a map has the key, or a set has the value. In a vector, it asks for the place and not for the value." :try [(contains? {:a nil} :a) (contains? [7 8] 7)] :gives [true false]}
{:name empty? :in [[coll]] :doc "True when there are no items. nil is empty too." :try (empty? []) :gives true}
{:name some :in [[f xs]] :doc "The first result of `f` that is not nil or false, or nil. With a set for `f`, it looks for a value." :try [(some even? [1 2]) (some #{:b} [:a :b])] :gives [true :b]}
{:name every? :in [[f xs]] :doc "True when `f` is true for each item." :try (every? pos? [1 2]) :gives true}
{:name not-any? :in [[f xs]] :doc "True when `f` is true for no item." :try (not-any? neg? [1 2]) :gives true}
{:name not-every? :in [[f xs]] :doc "True when `f` is not true for one item or more." :try (not-every? pos? [1 -2]) :gives true}

;; Each item
{:name map :in [[f] [f xs] [f xs & more]] :doc "Calls `f` with each item, and gives the results. With more lists, `f` gets an item of each. On a vector or a list it works at once, and on a lazy sequence it is lazy. With no list, it is a transducer." :try (map inc [1 2 3]) :gives [2 3 4]}
{:name mapv :in [[f xs] [f xs & more]] :doc "As `map`, and always gives a vector." :try (mapv + [1 2] [10 20]) :gives [11 22]}
{:name map-indexed :in [[f] [f xs]] :doc "Calls `f` with the place of each item, from 0, and the item. With no list, it is a transducer." :try (map-indexed vector [:a :b]) :gives [[0 :a] [1 :b]]}
{:name mapcat :in [[f] [f xs] [f xs & more]] :doc "As `map`, but each result is a list, and all of them become one list. With no list, it is a transducer." :try (mapcat (fn [x] [x x]) [1 2]) :gives [1 1 2 2]}
{:name filter :in [[f] [f xs]] :doc "The items for which `f` is true. With no list, it is a transducer." :try (filter pos? [1 -2 3]) :gives [1 3]}
{:name filterv :in [[f xs]] :doc "As `filter`, and always gives a vector." :try (filterv pos? [1 -2 3]) :gives [1 3]}
{:name remove :in [[f] [f xs]] :doc "The items for which `f` is not true. With no list, it is a transducer." :try (remove nil? [1 nil 2]) :gives [1 2]}
{:name keep :in [[f] [f xs]] :doc "The results of `f` that are not nil. With no list, it is a transducer." :try (keep :a [{:a 1} {} {:a 3}]) :gives [1 3]}
{:name keep-indexed :in [[f] [f xs]] :doc "Calls `f` with the place of each item and the item, and gives the results that are not nil. With no list, it is a transducer." :try (keep-indexed (fn [i x] (if (odd? i) x)) [:a :b :c :d]) :gives [:b :d]}
{:name reduce :in [[f xs] [f start xs]] :doc "Goes through the items and keeps one value: `f` gets the value so far and the next item, and gives the new value. `reduced` ends it early." :try (reduce + 0 [1 2 3]) :gives 6}
{:name reduce-kv :in [[f start m]] :doc "As `reduce` for a map: `f` gets the value so far, a key and its value." :try (reduce-kv (fn [sum _ n] (+ sum n)) 0 {:a 1 :b 2}) :gives 3}
{:name run! :in [[f xs]] :doc "Calls `f` with each item, and gives nil. `f` is a function value, so it cannot print: use `doseq` for that." :try (run! inc [1 2]) :gives nil}

;; A part of a list
{:name first :in [[xs]] :doc "The first item, or nil." :try (first [1 2 3]) :gives 1}
{:name second :in [[xs]] :doc "The second item, or nil." :try (second [1 2 3]) :gives 2}
{:name ffirst :in [[xs]] :doc "The first item of the first item." :try (ffirst [[1 2] [3]]) :gives 1}
{:name last :in [[xs]] :doc "The last item, or nil." :try (last [1 2 3]) :gives 3}
{:name rest :in [[xs]] :doc "All items but the first. It is an empty list when there are no more." :try (rest [1 2 3]) :gives (2 3)}
{:name next :in [[xs]] :doc "All items but the first, or nil when there are no more." :try (next [1]) :gives nil}
{:name butlast :in [[xs]] :doc "All items but the last, or nil when there are no more." :try (butlast [1 2 3]) :gives (1 2)}
{:name nth :in [[xs i] [xs i default]] :doc "The item at the place `i`, from 0. With no such place, it is a failure, or `default` when you give one." :try (nth [:a :b] 5 :none) :gives :none}
{:name take :in [[n] [n xs]] :doc "The first `n` items. With no list, it is a transducer." :try (take 2 (range)) :gives [0 1]}
{:name drop :in [[n] [n xs]] :doc "All items after the first `n`. With no list, it is a transducer." :try (drop 2 [1 2 3]) :gives [3]}
{:name take-last :in [[n xs]] :doc "The last `n` items, or nil." :try (take-last 2 [1 2 3]) :gives [2 3]}
{:name drop-last :in [[xs] [n xs]] :doc "All items but the last one, or but the last `n`." :try (drop-last [1 2 3]) :gives [1 2]}
{:name take-while :in [[f] [f xs]] :doc "The items from the start as long as `f` is true. With no list, it is a transducer." :try (take-while pos? [2 1 -1 3]) :gives [2 1]}
{:name drop-while :in [[f] [f xs]] :doc "All items from the first one for which `f` is not true. With no list, it is a transducer." :try (drop-while pos? [2 1 -1 3]) :gives [-1 3]}
{:name take-nth :in [[n] [n xs]] :doc "The first item, and then each `n`th one. With no list, it is a transducer." :try (take-nth 2 [0 1 2 3 4]) :gives (0 2 4)}
{:name split-at :in [[n xs]] :doc "Two lists: the first `n` items, and the others." :try (split-at 1 [1 2 3]) :gives [[1] [2 3]]}
{:name split-with :in [[f xs]] :doc "Two lists: what `take-while` gives, and what `drop-while` gives." :try (split-with pos? [1 -1 2]) :gives [[1] [-1 2]]}
{:name subvec :in [[v start] [v start end]] :doc "The part of a vector from the place `start` up to `end`, but without `end`." :try (subvec [:a :b :c :d] 1 3) :gives [:b :c]}
{:name peek :in [[coll]] :doc "The last item of a vector, or the first item of a list." :try (peek [1 2 3]) :gives 3}
{:name pop :in [[coll]] :doc "A vector without its last item, or a list without its first item." :try (pop [1 2 3]) :gives [1 2]}

;; A new list
{:name range :in [[] [end] [start end] [start end step]] :doc "The numbers from `start`, or 0, up to `end`, but without `end`. With no `end`, it is lazy and never stops." :try (range 1 8 2) :gives [1 3 5 7]}
{:name repeat :in [[x] [n x]] :doc "The same value `n` times. With no `n`, it is lazy and never stops." :try (repeat 3 :a) :gives [:a :a :a]}
{:name repeatedly :in [[f] [n f]] :doc "Calls `f` with no values, `n` times, and gives the results. With no `n`, it is lazy and never stops." :try (repeatedly 2 (constantly 7)) :gives [7 7]}
{:name iterate :in [[f x]] :doc "The lazy sequence `x`, `(f x)`, `(f (f x))` and so on. It never stops." :try (take 4 (iterate inc 5)) :gives [5 6 7 8]}
{:name cycle :in [[xs]] :doc "The items again and again, as a lazy sequence that never stops." :try (take 5 (cycle [1 2])) :gives [1 2 1 2 1]}
{:name lazy-seq :kind macro :in [[& body]] :doc "A sequence whose code runs only when somebody needs its items. The body gives a list or nil." :try (take 3 ((fn from [n] (lazy-seq (cons n (from (inc n))))) 1)) :gives [1 2 3]}
{:name lazy-cat :kind macro :in [[& colls]] :doc "As `concat`, but the code of each list runs only when somebody needs its items." :try (take 3 (lazy-cat [1 2] (range))) :gives [1 2 0]}
{:name doall :in [[xs] [n xs]] :doc "Makes all items of a lazy sequence, and gives them as a list. With `n`, only the first ones must be ready." :try (doall (take-while pos? (iterate dec 2))) :gives (2 1)}
{:name dorun :in [[xs] [n xs]] :doc "Makes all items of a lazy sequence, or the first `n`, and gives nil." :try (dorun [1 2]) :gives nil}
{:name list :in [[& items]] :doc "A list of the values." :try (list 1 2) :gives (1 2)}
{:name list* :in [[xs] [x xs] [x y & more]] :doc "A list of the values, and the last one is a list whose items come after the others." :try (list* 1 2 [3 4]) :gives (1 2 3 4)}
{:name vector :in [[& items]] :doc "A vector of the values." :try (vector 1 2) :gives [1 2]}
{:name vec :in [[xs]] :doc "The items as a vector." :try (vec '(1 2)) :gives [1 2]}
{:name cons :in [[x xs]] :doc "A list with `x` before the items of `xs`." :try (cons 1 [2 3]) :gives (1 2 3)}
{:name conj :in [[] [coll] [coll x] [coll x & more]] :doc "Adds values: at the end of a vector, at the start of a list, and as `[key value]` or a map to a map." :try [(conj [1] 2) (conj '(1) 2)] :gives [[1 2] (2 1)]}
{:name concat :in [[] [xs] [xs ys] [xs ys & more]] :doc "One list with the items of all lists." :try (concat [1 2] [3]) :gives (1 2 3)}
{:name into :in [[] [to] [to from] [to xf from]] :doc "Adds all items of `from` to `to`. With a transducer `xf`, each item goes through its steps first." :try [(into [1] [2 3]) (into {} [[:a 1]])] :gives [[1 2 3] {:a 1}]}
{:name interleave :in [[] [xs] [xs ys] [xs ys & more]] :doc "The first item of each list, then the second item of each, and so on. The shortest list ends it." :try (interleave [1 2] [:a :b]) :gives [1 :a 2 :b]}
{:name interpose :in [[x] [x xs]] :doc "The items with `x` between them. With no list, it is a transducer." :try (interpose 0 [1 2 3]) :gives [1 0 2 0 3]}
{:name flatten :in [[xs]] :doc "All items of the lists in lists as one list." :try (flatten [1 [2 [3]]]) :gives [1 2 3]}
{:name replace :in [[m] [m xs]] :doc "The items, but an item that is a key of `m` becomes its value. With no list, it is a transducer." :try (replace {1 :one} [1 2]) :gives [:one 2]}
{:name seq :in [[coll]] :doc "The items as a list, or nil when there are none. So it is a good test for \"not empty\"." :try [(seq [1 2]) (seq [])] :gives [(1 2) nil]}
{:name not-empty :in [[coll]] :doc "The collection, or nil when it is empty." :try [(not-empty [1]) (not-empty [])] :gives [[1] nil]}
{:name empty :in [[coll]] :doc "The same kind of collection, with no items." :try (empty [1 2]) :gives []}
{:name count :in [[coll]] :doc "The number of items, or of characters in a text. nil has 0." :try [(count [1 2]) (count "abc")] :gives [2 3]}

;; Order and groups
{:name sort :in [[xs] [less xs]] :doc "The items in order. `less` compares two items: with `>`, the biggest one is first." :try [(sort [3 1 2]) (sort > [3 1 2])] :gives [[1 2 3] [3 2 1]]}
{:name sort-by :in [[f xs] [f less xs]] :doc "The items in the order of their `(f item)`. Equal ones keep their order." :try (sort-by count ["bbb" "a" "cc"]) :gives ["a" "cc" "bbb"]}
{:name reverse :in [[xs]] :doc "The items from the last to the first." :try (reverse [1 2 3]) :gives (3 2 1)}
{:name distinct :in [[] [xs]] :doc "Each item only once, at its first place. With no list, it is a transducer." :try (distinct [1 2 1]) :gives [1 2]}
{:name dedupe :in [[] [xs]] :doc "Drops an item that is equal to the one before it. With no list, it is a transducer." :try (dedupe [1 1 2 1]) :gives (1 2 1)}
{:name group-by :in [[f xs]] :doc "A map from each `(f item)` to a vector of its items." :try (group-by odd? [1 2 3]) :gives {true [1 3], false [2]}}
{:name partition :in [[n xs] [n step xs] [n step pad xs]] :doc "Lists of `n` items. A new one starts each `step` items. A last list that is too short is dropped, or filled from `pad`." :try (partition 2 [1 2 3 4 5]) :gives [[1 2] [3 4]]}
{:name partition-all :in [[n] [n xs] [n step xs]] :doc "Lists of `n` items. The last one can be shorter. With no list, it is a transducer." :try (partition-all 2 [1 2 3]) :gives [[1 2] [3]]}
{:name partition-by :in [[f] [f xs]] :doc "Starts a new list each time that `(f item)` changes. With no list, it is a transducer." :try (partition-by odd? [1 3 2 5]) :gives [[1 3] [2] [5]]}
{:name frequencies :in [[xs]] :doc "A map from each item to how often it is there." :try (frequencies [:a :b :a]) :gives {:a 2, :b 1}}
{:name max-key :in [[f x] [f x y] [f x y & more]] :doc "The value with the biggest `(f value)`." :try (max-key count "a" "bbb" "cc") :gives "bbb"}
{:name min-key :in [[f x] [f x y] [f x y & more]] :doc "The value with the smallest `(f value)`." :try (min-key count "aa" "b" "cc") :gives "b"}

;; Maps and sets
{:name get :in [[coll key] [coll key default]] :doc "The value at a key of a map, or at a place of a vector. With no such key, nil or `default`." :try [(get {:a 1} :a) (get {:a 1} :b 0)] :gives [1 0]}
{:name get-in :in [[m keys] [m keys default]] :doc "The value at the end of a path of keys, or nil or `default`." :try (get-in {:a {:b 2}} [:a :b]) :gives 2}
{:name assoc :in [[m key value] [m key value & more]] :doc "A map with new values at the keys. In a vector, the key is a place." :try [(assoc {:a 1} :b 2) (assoc [1 2] 0 9)] :gives [{:a 1, :b 2} [9 2]]}
{:name assoc-in :in [[m keys value]] :doc "Puts a value at the end of a path of keys. A map that is not there yet is made." :try (assoc-in {} [:a :b] 1) :gives {:a {:b 1}}}
{:name update :in [[m key f] [m key f x] [m key f x & more]] :doc "Changes the value at a key: the new one is `(f old x ..)`." :try (update {:a 1} :a + 10) :gives {:a 11}}
{:name update-in :in [[m keys f & more]] :doc "Changes the value at the end of a path of keys with `f`." :try (update-in {:a {:b 1}} [:a :b] inc) :gives {:a {:b 2}}}
{:name update-vals :in [[m f]] :doc "A map with the same keys, and `(f value)` for each value." :try (update-vals {:a 1 :b 2} inc) :gives {:a 2, :b 3}}
{:name update-keys :in [[m f]] :doc "A map with the same values, and `(f key)` for each key." :try (update-keys {:a 1} name) :gives {"a" 1}}
{:name dissoc :in [[m key] [m key & more]] :doc "A map without the keys." :try (dissoc {:a 1 :b 2} :a) :gives {:b 2}}
{:name merge :in [[& maps]] :doc "One map with the entries of all maps. A later map wins." :try (merge {:a 1 :b 2} {:b 3}) :gives {:a 1, :b 3}}
{:name merge-with :in [[f & maps]] :doc "One map with the entries of all maps. For a key that is there already, the value is `(f old new)`." :try (merge-with + {:a 1} {:a 2 :b 3}) :gives {:a 3, :b 3}}
{:name select-keys :in [[m keys]] :doc "A map with only these keys." :try (select-keys {:a 1 :b 2} [:a :c]) :gives {:a 1}}
{:name zipmap :in [[keys vals]] :doc "A map from each key to the value at the same place." :try (zipmap [:a :b] [1 2]) :gives {:a 1, :b 2}}
{:name find :in [[m key]] :doc "The entry `[key value]`, or nil." :try (find {:a nil} :a) :gives [:a nil]}
{:name key :in [[entry]] :doc "The key of an entry of a map." :try (key (first {:a 1})) :gives :a}
{:name val :in [[entry]] :doc "The value of an entry of a map." :try (val (first {:a 1})) :gives 1}
{:name keys :in [[m]] :doc "The keys of a map, or nil when it is empty." :try [(keys {:a 1 :b 2}) (keys {})] :gives [[:a :b] nil]}
{:name vals :in [[m]] :doc "The values of a map, or nil when it is empty." :try [(vals {:a 1 :b 2}) (vals {})] :gives [[1 2] nil]}
{:name hash-map :in [[] [& keys-and-values]] :doc "A map of keys and values that stand in turn." :try (hash-map :a 1) :gives {:a 1}}
{:name hash-set :in [[] [& items]] :doc "A set of the values." :try (hash-set 1 1) :gives #{1}}
{:name set :in [[xs]] :doc "The items as a set, each only once." :try (set [1 1]) :gives #{1}}
{:name disj :in [[s] [s x] [s x & more]] :doc "A set without the values." :try (disj #{1 2} 2) :gives #{1}}

;; Functions as values
{:name apply :in [[f xs] [f x xs] [f x y & more]] :doc "Calls `f` with the items of the last list as its values. Values before the list come first." :try (apply + 1 [2 3]) :gives 6}
{:name partial :in [[f] [f x] [f x & more]] :doc "A function that calls `f` with these values first, and then with its own." :try (map (partial + 10) [1 2]) :gives [11 12]}
{:name comp :in [[] [f] [f g] [f g & more]] :doc "A function that calls the last function first, and gives each result to the one before. With transducers, the first one gets each item first." :try ((comp str inc) 4) :gives "5"}
{:name complement :in [[f]] :doc "A function that is true when `f` is not." :try (filter (complement nil?) [1 nil]) :gives [1]}
{:name constantly :in [[x]] :doc "A function that always gives `x`." :try (map (constantly 0) [1 2]) :gives [0 0]}
{:name juxt :in [[f] [f g] [f g & more]] :doc "A function that gives a vector with the result of each function." :try ((juxt first last) [1 2 3]) :gives [1 3]}
{:name fnil :in [[f x] [f x y] [f x y z]] :doc "As `f`, but `x` takes the place of a first value that is nil. `y` and `z` do the same for the next ones." :try (update {} :n (fnil inc 0)) :gives {:n 1}}
{:name every-pred :in [[f] [f g] [f g & more]] :doc "A function that is true when all functions are true for all its values." :try (filter (every-pred pos? even?) [-2 1 2]) :gives [2]}
{:name some-fn :in [[f] [f g] [f g & more]] :doc "A function that gives the first result that is not nil or false." :try (map (some-fn :a :b) [{:a 1} {:b 2}]) :gives [1 2]}

;; Transducers
{:name transduce :in [[xf f xs] [xf f start xs]] :doc "As `reduce`, but each item goes through the steps of the transducer `xf` first. At the end, it calls `f` with only the result." :try (transduce (map inc) + 0 [1 2]) :gives 5}
{:name sequence :in [[xs] [xf xs] [xf xs & more]] :doc "The items after the steps of the transducer `xf`, as a list. It is lazy when `xs` is." :try (sequence (map inc) [1 2]) :gives (2 3)}
{:name eduction :in [[xf xs] [xf & more]] :doc "The items after the steps of one or more transducers. The list comes last." :try (eduction (map inc) (filter even?) [1 2 3]) :gives (2 4)}
{:name completing :in [[f] [f end]] :doc "Makes `f` ready for `transduce`: with one value, the new function gives `(end value)`, or the value itself." :try (transduce (map inc) (completing + str) 0 [1 2]) :gives "5"}
{:name cat :in [[rf]] :doc "A transducer for items that are lists: their items go on one by one." :try (into [] cat [[1 2] [3]]) :gives [1 2 3]}
{:name halt-when :in [[f] [f end]] :doc "A transducer that ends all at the first item for which `f` is true. The value of the `into` or `transduce` is then this item, or `(end result item)`." :try [(into [] (halt-when neg?) [1 -2 3]) (into [] (halt-when neg? conj) [1 -2 3])] :gives [-2 [1 -2]]}
{:name reduced :in [[x]] :doc "Ends a `reduce` at once, with this value." :try (reduce (fn [a x] (if (> x 2) (reduced a) (+ a x))) 0 (range)) :gives 3}
{:name reduced? :in [[x]] :doc "True for what `reduced` gives." :try (reduced? (reduced 1)) :gives true}
{:name unreduced :in [[x]] :doc "The value in a `reduced`, or `x` itself." :try (unreduced (reduced 1)) :gives 1}
{:name ensure-reduced :in [[x]] :doc "`(reduced x)`, or `x` itself when it is one already." :try (reduced? (ensure-reduced 1)) :gives true}

;; Names and text
{:name str :in [[] [x] [x & more]] :doc "One text from all values. nil gives nothing." :try (str "a" 1 nil :b) :gives "a1:b"}
{:name pr-str :in [[x]] :doc "The value as a text that can be read again: a text keeps its quotes." :try (pr-str {:a "b"}) :gives "{:a \"b\"}"}
{:name println :in [[& more]] :doc "Prints the values with a blank between them, and a new line. It gives nil. It cannot be a function value: call it." :use (println "a" 1)}
{:name subs :in [[s start] [s start end]] :doc "The part of a text from the place `start` up to `end`, but without `end`." :try (subs "hello" 1 3) :gives "el"}
{:name format :in [[pattern & values]] :doc "Puts the values into a text: `%s` for each value, `%d` for whole numbers, `%.2f` for floats." :try (format "%s: %05.2f" "a" 3.14159) :gives "a: 03.14"}
{:name name :in [[x]] :doc "The text of a keyword or a symbol, without what is before its `/`." :try [(name :id) (name :user/id)] :gives ["id" "id"]}
{:name namespace :in [[x]] :doc "The text before the `/` of a keyword or a symbol, or nil." :try [(namespace :user/id) (namespace :id)] :gives ["user" nil]}
{:name keyword :in [[x]] :doc "A keyword from a text or a symbol." :try (keyword "a") :gives :a}
{:name symbol :in [[x]] :doc "A symbol from a text." :try (symbol "a") :gives a}

;; Special forms and definitions
{:name if :kind special-form :in [[test then else?]] :doc "Gives `then` when the test is not nil or false, and `else` or nil when it is. With types, the test must be true or false." :try (if (pos? 1) :yes :no) :gives :yes}
{:name do :kind special-form :in [[& body]] :doc "Runs all steps, and gives the value of the last one." :try (do 1 2) :gives 2}
{:name let :kind macro :in [[bindings & body]] :doc "Gives names to values for its body. A name can be a pattern, such as `[a b]` or `{:keys [a]}`, and can have a type: `[n :- i64 1]`." :try (let [a 1 {:keys [b]} {:b 2}] (+ a b)) :gives 3}
{:name loop :kind macro :in [[bindings & body]] :doc "As `let`, but `recur` in it starts the body again with new values." :try (loop [i 0 sum 0] (if (< i 4) (recur (inc i) (+ sum i)) sum)) :gives 6}
{:name recur :kind special-form :in [[& values]] :doc "Starts the `loop` or the function around it again with these values. It must be the last step. In a method of a `defrecord` or a `reify`, it gives all values but the first one." :try (loop [n 3] (if (pos? n) (recur (dec n)) :end)) :gives :end}
{:name fn :kind macro :in [[params & body] [name? params & body]] :doc "A function value. It holds copies of the values that it uses, and cannot use the outside world. `#(* 2 %)` is a short one." :try ((fn [a b] (* a b)) 2 3) :gives 6}
{:name quote :kind special-form :in [[form]] :doc "The code itself as data, and not its value. `'x` is short for `(quote x)`." :try '(+ 1 2) :gives (+ 1 2)}
{:name if-let :kind macro :in [[binding then] [binding then else]] :doc "Gives a name to a value, and runs `then` when the value is not nil or false. If it is, `else`." :try (if-let [x (:a {:a 1})] (inc x) :none) :gives 2}
{:name & :kind special-form :in [] :doc "In a list of parameters: the name after it gets all other values as a list, or nil." :try ((fn [a & more] more) 1 2 3) :gives (2 3)}
{:name throw :kind special-form :in [[failure]] :doc "Stops with a failure, such as `(ex-info \"text\" {})`. The next `try` with a fitting `catch` gets it." :use (throw (ex-info "no such user" {:id 7}))}
{:name try :kind special-form :in [[body* catch* finally?]] :doc "Runs its body. When a step fails, the first `catch` that fits gives the value." :try (try (throw (ex-info "no" {})) (catch Exception e (ex-message e))) :gives "no"}
{:name catch :kind special-form :in [[type name & body]] :doc "At the end of a `try`: runs when the body failed with this type. `Exception` is each failure." :try (try (nth [] 5) (catch Exception _ :none)) :gives :none}
{:name finally :kind special-form :in [[& body]] :doc "The last part of a `try`: runs after the body, also after a failure. When it fails too, its own failure counts." :use (try (work) (finally (println "done")))}
{:name ns :kind macro :in [[name & requires]] :doc "The first form of a file: its name, and the files and libraries that it needs." :use (ns app.main (:require [app.tools :as t :refer [half]] [clojure.string :as str]))}
{:name defn :kind macro :in [[name doc? params & body] [name doc? & lists]] :doc "Defines a function. Types are optional: `[n :- i64] :- i64`. A map before the body has `:pre`, `:post`, `:needs` and `:fails`." :use (defn half "Half of `n`." [n :- i64] :- i64 {:pre [(pos? n)]} (quot n 2))}
{:name defmacro :kind macro :in [[name doc? params & body]] :doc "Defines a macro: it gets code as data, and gives new code. It runs while Bloonk compiles the file." :use (defmacro unless [test & body] `(if ~test nil (do ~@body)))}
{:name defmulti :kind macro :in [[name doc? pick & options]] :doc "Defines a function with many methods. The value of `pick` for the arguments selects the `defmethod`. `:default ::other` names the value for all others, and `:hierarchy` takes an atom with a hierarchy." :use (defmulti area :shape)}
{:name defmethod :kind macro :in [[name value params & body]] :doc "The code of a `defmulti` for one value of its `pick`, and for the tags below it, see `derive`. `:default` is for all other values. It can be in another file: `(defmethod s/area ..)`." :use (defmethod area :circle [{:keys [r]}] (* 3 r r))}
{:name derive :in [[tag parent] [h tag parent]] :doc "Says that a tag is a kind of another one, so methods for the parent work for it too. With two tags, it stands at the top level of a file, for the whole program. With a hierarchy before them, gives a new hierarchy." :try (parents (derive (make-hierarchy) :circle :shape) :circle) :gives #{:shape}}
{:name underive :in [[tag parent] [h tag parent]] :doc "Takes away what `derive` said, in the same two ways." :try (isa? (underive (derive (make-hierarchy) :circle :shape) :circle :shape) :circle :shape) :gives false}
{:name prefer-method :in [[name better other]] :doc "Says which method of a `defmulti` runs when two of them fit and none is nearer. It stands at the top level of a file." :use (prefer-method area ::rect ::shape)}
{:name make-hierarchy :in [[]] :doc "A hierarchy with no tags, for `derive`." :try (isa? (derive (make-hierarchy) :circle :shape) :circle :shape) :gives true}
{:name isa? :in [[tag parent] [h tag parent]] :doc "True when both are equal, or when `derive` put the tag below the parent, also in steps. In two vectors, it asks for each pair." :try [(isa? :a :a) (isa? (derive (make-hierarchy) :circle :shape) [:circle 1] [:shape 1])] :gives [true true]}
{:name parents :in [[tag] [h tag]] :doc "The set of the tags right above this one, or nil." :try (parents (-> (make-hierarchy) (derive :ball :circle) (derive :circle :shape)) :ball) :gives #{:circle}}
{:name ancestors :in [[tag] [h tag]] :doc "The set of all tags above this one, or nil." :try (count (ancestors (-> (make-hierarchy) (derive :ball :circle) (derive :circle :shape)) :ball)) :gives 2}
{:name descendants :in [[tag] [h tag]] :doc "The set of all tags below this one, or nil." :try (count (descendants (-> (make-hierarchy) (derive :ball :circle) (derive :circle :shape)) :shape)) :gives 2}
{:name defprotocol :kind macro :in [[name & signatures]] :doc "Names functions, and the type of the first value picks their code. `defrecord`, `extend-type`, `extend-protocol` and `reify` give the code, also in other files." :use (defprotocol Shape (area [this]) (scale [this n]))}
{:name deftrait :ns bloonk.core :kind special-form :in [[name & functions]] :doc "Names functions for values with types, and the type of the first value picks their code before the program runs. `self` is of the type itself. A function can have default code. `extend-type` gives the code for a type." :use (deftrait Priced (price [self] :- i64) (with-tax [self n :- i64] :- i64 (+ n (price self))))}
{:name defrecord :kind macro :in [[name fields & protocols-and-methods]] :doc "Defines a map with a type. `(->Circle 2)` and `(map->Circle {:r 2})` make one." :use (defrecord Circle [r] Shape (area [_] (* 3 r r)))}
{:name extend-type :kind macro :in [[type & protocols-and-methods]] :doc "Gives methods of protocols to one type, also of other files: `(extend-type s/Circle n/Named ..)`. For a trait, the type is a `defstruct`, `i64`, `str` or another type: `(extend-type Item Priced (price [x] (:cents x)))`." :use (extend-type String Shape (area [s] (count s)))}
{:name extend-protocol :kind macro :in [[protocol & types-and-methods]] :doc "Gives methods of one protocol to many types. `Object` is for all others but nil." :use (extend-protocol Shape nil (area [_] 0) Object (area [_] 1))}
{:name reify :kind macro :in [[& protocols-and-methods]] :doc "Makes a value with methods of protocols. Its code sees the locals around it and keeps copies of them, and it can print and use files, which a `fn` cannot." :use (let [r 2] (reify Shape (area [_] (* 3 r r)) (scale [_ n] (* r n))))}
{:name def :kind special-form :in [[name value]] :doc "Keeps a value under a name. It works only in a REPL, and a file has `defn`. `(def x :- i64 1)` keeps the type too." :use (def ann {:name "Ann" :age 41})}
{:name require :in [[& libs]] :doc "In a REPL: makes the names of another file or of a library ready. In a file, `ns` does this." :use (require '[app.tools :as t] '[clojure.set :as set])}

;; Macros
{:name when :kind macro :in [[test & body]] :doc "Runs its body when the test is not nil or false. If it is, gives nil." :try (when (pos? 1) :a :b) :gives :b}
{:name when-not :kind macro :in [[test & body]] :doc "Runs its body when the test is nil or false." :try (when-not (pos? -1) :b) :gives :b}
{:name if-not :kind macro :in [[test then] [test then else]] :doc "As `if`, with the two parts changed." :try (if-not nil :a :b) :gives :a}
{:name when-let :kind macro :in [[binding & body]] :doc "Gives a name to a value, and runs its body when the value is not nil or false." :try (when-let [x (:a {:a 1})] (inc x)) :gives 2}
{:name if-some :kind macro :in [[binding then] [binding then else]] :doc "As `if-let`, but only nil is no value: `false` is one." :try (if-some [x false] [x] :none) :gives [false]}
{:name when-some :kind macro :in [[binding & body]] :doc "As `when-let`, but only nil is no value: `false` is one." :try (when-some [x false] [x]) :gives [false]}
{:name cond :kind macro :in [[& tests-and-values]] :doc "The value after the first test that is not nil or false. `:else` is a test that is always true." :try (cond (neg? 5) :below (pos? 5) :above :else :zero) :gives :above}
{:name condp :kind macro :in [[f x & tests-and-values]] :doc "The value after the first test for which `(f test x)` is true. `test :>> g` gives `(g (f test x))`, and a last value alone is for all else." :try (condp = 2 1 :one 2 :two :many) :gives :two}
{:name case :kind macro :in [[x & values-and-results]] :doc "The result after the fixed value that is equal to `x`. `(1 2)` stands for 1 or 2, and a last result alone is for all else." :try (case 2 1 "one" (2 3) "few" "many") :gives "few"}
{:name for :kind macro :in [[bindings body]] :doc "The value of the body for each item, and for each pair of items with more lists. It knows `:when`, `:let` and `:while`. It is lazy when one of the lists is, and else works at once." :try (for [x [1 2 3] :when (odd? x) y [:a :b]] [x y]) :gives [[1 :a] [1 :b] [3 :a] [3 :b]]}
{:name doseq :kind macro :in [[bindings & body]] :doc "Runs its body for each item, and gives nil. It knows `:when`, `:let` and `:while`." :use (doseq [x [1 2 3] :when (odd? x)] (println x))}
{:name dotimes :kind macro :in [[binding & body]] :doc "Runs its body `n` times. The name gets 0, 1 and so on." :use (dotimes [i 3] (println i))}
{:name -> :kind macro :in [[x & steps]] :doc "Puts `x` into the first step as its first value, the result into the next step, and so on." :try (-> {:a 1} (assoc :b 2) (dissoc :a)) :gives {:b 2}}
{:name ->> :kind macro :in [[x & steps]] :doc "Puts `x` into the first step as its last value, the result into the next step, and so on." :try (->> [1 2 3] (map inc) (filter even?)) :gives [2 4]}
{:name as-> :kind macro :in [[x name & steps]] :doc "Gives `x` a name for the first step, its result the same name for the next step, and so on." :try (as-> 5 n (- n 1) (* 2 n)) :gives 8}
{:name some-> :kind macro :in [[x & steps]] :doc "As `->`, but it stops with nil at the first result that is nil." :try (some-> {:a {}} :a :b inc) :gives nil}
{:name some->> :kind macro :in [[x & steps]] :doc "As `->>`, but it stops with nil at the first result that is nil." :try (some->> [1 2] (map inc) (reduce +)) :gives 5}
{:name cond-> :kind macro :in [[x & tests-and-steps]] :doc "As `->`, but each step has a test before it, and runs only when the test is true." :try (cond-> 1 true inc false (* 10)) :gives 2}
{:name cond->> :kind macro :in [[x & tests-and-steps]] :doc "As `->>`, but each step has a test before it, and runs only when the test is true." :try (cond->> [1 2] true (map inc) false (filter even?)) :gives [2 3]}
{:name doto :kind macro :in [[x & steps]] :doc "Runs each step with `x` as its first value, and gives `x`. Values never change, so it is for steps such as `println`." :try (doto 5 (max 9)) :gives 5}
{:name letfn :kind macro :in [[functions & body]] :doc "Local functions that can call each other." :try (letfn [(even [n] (if (= n 0) true (odd (dec n)))) (odd [n] (if (= n 0) false (even (dec n))))] (even 10)) :gives true}
{:name comment :kind macro :in [[& body]] :doc "Gives nil, and its body never runs. So it is a place for code to try." :try (comment (+ 1 2)) :gives nil}

;; Failures
{:name ex-info :in [[message data]] :doc "A failure with a text and a map, for `throw`." :try (ex-message (ex-info "no" {:id 7})) :gives "no"}
{:name ex-message :in [[failure]] :doc "The text of a failure." :try (try (throw (ex-info "no" {})) (catch Exception e (ex-message e))) :gives "no"}
{:name ex-data :in [[failure]] :doc "The map of an `ex-info`." :try (try (throw (ex-info "no" {:id 7})) (catch Exception e (ex-data e))) :gives {:id 7}}

;; Values that change
{:name atom :in [[x]] :doc "A place for a value that changes. It works only in the `:let` of a `deflayer`." :use (deflayer Memory :- Notes {:let [notes (atom {})]} (save [k v] (swap! notes assoc k v)))}
{:name deref :in [[x]] :doc "The value in an atom or a ref now. `@x` is short for `(deref x)`." :use (get @notes "a")}
{:name swap! :in [[a f] [a f x] [a f x & more]] :doc "Changes an atom: the new value is `(f old x ..)`. No other task can come between." :use (swap! notes assoc "a" 1)}
{:name reset! :in [[a x]] :doc "Puts a new value into an atom." :use (reset! notes {})}
{:name ref :in [[x]] :doc "A place for a value that changes only in a `dosync`. It ends with its function, and goes into others as `[r :- Ref]`." :use (let [money (ref {:ann 100})] (dosync (alter money update :ann - 30)) @money)}
{:name dosync :kind macro :in [[& body]] :doc "Changes of refs that happen all together, or not at all when a step fails. The body runs once." :use (dosync (alter a - 10) (alter b + 10))}
{:name alter :in [[r f & more]] :doc "Changes a ref in a `dosync`: the new value is `(f old x ..)`." :use (dosync (alter money update :ann - 30))}
{:name commute :in [[r f & more]] :doc "The same as `alter`." :use (dosync (commute hits inc))}
{:name ref-set :in [[r x]] :doc "Puts a new value into a ref, in a `dosync`." :use (dosync (ref-set log []))}
{:name ensure :in [[r]] :doc "The value of a ref in a `dosync`. No other transaction changes it before the end." :use (dosync (if (ensure is-open) (alter money inc)))}

;; Tasks
{:name pmap :in [[f xs]] :doc "As `map`, but the calls run at the same time. The function around it says `{:needs [std.tasks.Tasks]}`." :use (pmap (fn [path] (count (std.sys.Fs/read_text path))) paths)}
{:name pvalues :kind macro :in [[& calls]] :doc "Runs all calls at the same time, and gives a vector of their results." :use (let [[a b] (pvalues (f 1) (g 2))] (+ a b))}
{:name race :ns bloonk.core :kind macro :in [[call call & more]] :doc "Runs all calls at the same time, and gives the first result. The others stop." :use (race (ask server-1) (ask server-2))}
{:name with-timeout :ns bloonk.core :kind macro :in [[milliseconds & body]] :doc "Runs its body, but fails with `std.tasks.Timeout` when the time is over." :use (try (with-timeout 100 (ask server-1)) (catch std.tasks.Timeout _ :too-late))}
{:name Thread/sleep :in [[milliseconds]] :doc "Waits." :use (Thread/sleep 100)}

;; Forms of Bloonk
{:name match :ns bloonk.core :kind special-form :in [[x & patterns-and-values]] :doc "The value after the first pattern that fits. For an enum, a missing case is refused before the program runs." :use (match shape Shape/Empty 0 (Shape/Circle r) (* 3 r r))}
{:name defstruct :ns bloonk.core :kind special-form :in [[name fields options?]] :doc "Defines a type with fields that have types. `(User {:name \"Ann\" :age 41})` makes a value." :use (defstruct User [name :- str age :- i64] {:derive [Eq Data]})}
{:name defenum :ns bloonk.core :kind special-form :in [[name & variants]] :doc "Defines a type that is one of some variants. A variant can have fields." :use (defenum Shape Empty (Circle [r :- i64]) {:derive [Eq Show]})}
{:name deftype :ns bloonk.core :kind special-form :in [[name :- type rule]] :doc "Defines a type with a rule. `%` is the value. Blood refuses a value that breaks the rule." :use (deftype Percent :- u64 (<= % 100))}
{:name defservice :ns bloonk.core :kind special-form :in [[name & functions]] :doc "Says what a program asks from outside: functions with no code. A `deflayer` has the code." :use (defservice Notes (save [name text]) (find [name]))}
{:name deflayer :ns bloonk.core :kind special-form :in [[name params? :- service options? & functions]] :doc "The code for the functions of a service. `:let` has the values that live as long as the layer." :use (deflayer Memory :- Notes {:let [notes (atom {})]} (save [name text] (swap! notes assoc name text)) (find [name] (get @notes name)))}
{:name provide :ns bloonk.core :kind special-form :in [[layers & body]] :doc "Runs its body with these layers behind its services." :use (provide [Memory] (greet "Ann"))}
{:name defer :ns bloonk.core :kind special-form :in [[& body]] :doc "Runs at the end of the body that it is in, also after a failure. The last one runs first." :use (defer (std.sys.Fs/close_quiet file))}
{:name errdefer :ns bloonk.core :kind special-form :in [[& body]] :doc "As `defer`, but runs only after a failure." :use (errdefer (std.sys.Fs/remove path))}
{:name mut :ns bloonk.core :kind special-form :in [[name]] :doc "Lets a function of Blood change a local value in its place." :use (.push (mut xs) 1)}
{:name ? :ns bloonk.core :kind special-form :in [[call]] :doc "Passes on the failure of a call. Bloonk adds it by itself, and only code in a Blood file needs it." :use (? (price-of name))}
{:name unquote :kind special-form :in [[form]] :doc "In a template: puts in the value of a form. `~x` is short for it." :use (defmacro twice [x] `(+ ~x ~x))}
{:name unquote-splicing :kind special-form :in [[form]] :doc "In a template: puts in all items of a list. `~@xs` is short for it." :use (defmacro all [& xs] `(do ~@xs))}
{:name sandbox :ns bloonk.core :kind special-form :in [[code options? & clauses]] :doc "Runs code that comes as text. It can only calculate, and ask with `perform`. A clause such as `(:read [path] ..)` is the answer. A sandbox in a clause uses the steps of the one around it." :use (sandbox code {:steps 1000000} (:read [path] (Files/load path)))}
{:name perform :ns bloonk.core :kind special-form :in [[effect & values]] :doc "In a `sandbox` or on the web page: asks the code around it, and gives the answer." :use (perform :read "a.txt")}
{:name handle :ns bloonk.core :kind special-form :in [[body & clauses]] :doc "In a `sandbox` or on the web page: answers each `perform` in its body. `k` in `(:ask [x k] ..)` is the rest of the program." :use (handle (+ 1 (perform :ask)) (:ask [k] (k 41)))}

;; Tests and proofs
{:name deftest :ns clojure.test :kind macro :in [[name & body]] :doc "Defines a test. `bloonk test FILE.bloonk` runs it." :use (deftest halves (is (= (half 4) 2)))}
{:name is :ns clojure.test :kind macro :in [[test]] :doc "In a `deftest`: the test fails when this is not true. `(thrown? Exception (f))` is true when `f` fails." :use (is (= (half 4) 2))}
{:name testing :ns clojure.test :kind macro :in [[text & body]] :doc "In a `deftest`: runs its body. The text says what the body tests. It needs `[clojure.test :refer [testing]]`." :use (testing "small numbers" (is (= (half 4) 2)))}
{:name are :ns clojure.test :kind macro :in [[names test & values]] :doc "In a `deftest`: one `is` for each row of values, which take the place of the names. It needs `[clojure.test :refer [are]]`." :use (are [x y] (= (half x) y) 4 2, 6 3)}
{:name thrown? :ns clojure.test :kind special-form :in [[type & body]] :doc "Only in `(is (thrown? ..))`: true when the body fails with this type. `Exception` is each failure." :use (is (thrown? Exception (nth [] 5)))}
{:name defproperty :ns bloonk.core :kind special-form :in [[name params options? body]] :doc "Must be true for random values. Bloonk tries 200 of them, and shows the values that break it." :use (defproperty reverse-twice [xs :- (Vec i64) :in [0 9]] (= (rev (rev xs)) xs))}
{:name defmodel :ns bloonk.core :kind special-form :in [[name switches & parts]] :doc "A small machine with states and steps. `bloonk test` visits every state, and proves that no bad one can come." :use (defmodel airlock [interlock] (start (State {:open false})) (actions Action/Open) (step [s :- State a :- Action] (next-state s a)) (never "open" [s] (:open s)))}

;; clojure.string
{:name blank? :ns clojure.string :in [[s]] :doc "True for nil, for an empty text, and for a text with only blanks." :try (str/blank? " ") :gives true}
{:name capitalize :ns clojure.string :in [[s]] :doc "The first letter as a capital, and all others small." :try (str/capitalize "aNN") :gives "Ann"}
{:name ends-with? :ns clojure.string :in [[s part]] :doc "True when the text ends with `part`." :try (str/ends-with? "a.txt" ".txt") :gives true}
{:name includes? :ns clojure.string :in [[s part]] :doc "True when `part` is in the text." :try (str/includes? "hello" "ell") :gives true}
{:name index-of :ns clojure.string :in [[s part] [s part from]] :doc "The place of the first `part` in the text, or nil." :try (str/index-of "hello" "l") :gives 2}
{:name join :ns clojure.string :in [[xs] [between xs]] :doc "One text from all items, with `between` between them." :try (str/join ", " [1 2 3]) :gives "1, 2, 3"}
{:name last-index-of :ns clojure.string :in [[s part] [s part from]] :doc "The place of the last `part` in the text, or nil." :try (str/last-index-of "hello" "l") :gives 3}
{:name lower-case :ns clojure.string :in [[s]] :doc "All letters small." :try (str/lower-case "ABc") :gives "abc"}
{:name replace :ns clojure.string :in [[s from to]] :doc "Puts `to` in the place of each `from`, which is a text or a pattern." :try (str/replace "a  b" #" +" "-") :gives "a-b"}
{:name replace-first :ns clojure.string :in [[s from to]] :doc "Puts `to` in the place of the first `from`, which is a text or a pattern." :try (str/replace-first "a-b-c" "-" "+") :gives "a+b-c"}
{:name reverse :ns clojure.string :in [[s]] :doc "The characters from the last to the first." :try (str/reverse "abc") :gives "cba"}
{:name split :ns clojure.string :in [[s pattern] [s pattern limit]] :doc "The parts of the text between the places that fit the pattern, as a vector. `limit` is the most parts." :try (str/split "a, b,c" #",\s*") :gives ["a" "b" "c"]}
{:name split-lines :ns clojure.string :in [[s]] :doc "The lines of the text as a vector." :try (str/split-lines "a\nb") :gives ["a" "b"]}
{:name starts-with? :ns clojure.string :in [[s part]] :doc "True when the text starts with `part`." :try (str/starts-with? "hello" "he") :gives true}
{:name trim :ns clojure.string :in [[s]] :doc "The text with no blanks at its start and its end." :try (str/trim " a ") :gives "a"}
{:name trim-newline :ns clojure.string :in [[s]] :doc "The text with no new lines at its end." :try (str/trim-newline "a\n") :gives "a"}
{:name triml :ns clojure.string :in [[s]] :doc "The text with no blanks at its start." :try (str/triml " a ") :gives "a "}
{:name trimr :ns clojure.string :in [[s]] :doc "The text with no blanks at its end." :try (str/trimr " a ") :gives " a"}
{:name upper-case :ns clojure.string :in [[s]] :doc "All letters as capitals." :try (str/upper-case "abc") :gives "ABC"}

;; clojure.edn
{:name read-string :ns clojure.edn :in [[s] [options s]] :doc "The value in an EDN text. In a place with a type, it is checked. With the options `{:eof x}`, a text with no value gives `x`." :try (edn/read-string "{:a [1 2]}") :gives {:a [1 2]}}

;; clojure.set
{:name union :ns clojure.set :in [[] [a] [a b] [a b & more]] :doc "One set with the items of all sets." :try (set/union #{1 2} #{2 3}) :gives #{1 2 3}}
{:name intersection :ns clojure.set :in [[a] [a b] [a b & more]] :doc "The items that all sets have." :try (set/intersection #{1 2} #{2 3}) :gives #{2}}
{:name difference :ns clojure.set :in [[a] [a b] [a b & more]] :doc "The items of the first set that no other set has." :try (set/difference #{1 2} #{2 3}) :gives #{1}}
{:name subset? :ns clojure.set :in [[a b]] :doc "True when `b` has all items of `a`." :try (set/subset? #{1} #{1 2}) :gives true}
{:name superset? :ns clojure.set :in [[a b]] :doc "True when `a` has all items of `b`." :try (set/superset? #{1 2} #{1}) :gives true}
{:name select :ns clojure.set :in [[f s]] :doc "The set of the items for which `f` is true." :try (set/select even? #{1 2 3}) :gives #{2}}
{:name map-invert :ns clojure.set :in [[m]] :doc "A map from each value to its key." :try (set/map-invert {:a 1}) :gives {1 :a}}
{:name rename-keys :ns clojure.set :in [[m names]] :doc "The map with other keys. `names` is a map from the old key to the new one." :try (set/rename-keys {:a 1 :b 2} {:a :id}) :gives {:b 2, :id 1}}
{:name rename :ns clojure.set :in [[maps names]] :doc "A set of the maps with other keys, as from `rename-keys`." :try (set/rename #{{:a 1}} {:a :id}) :gives #{{:id 1}}}
{:name project :ns clojure.set :in [[maps keys]] :doc "A set of the maps with only these keys." :try (set/project #{{:a 1 :b 2}} [:a]) :gives #{{:a 1}}}
{:name index :ns clojure.set :in [[maps keys]] :doc "Groups maps by their values at these keys: a map from the shared part to a set of the maps that have it." :try (set/index #{{:a 1 :b 2}} [:a]) :gives {{:a 1} #{{:a 1, :b 2}}}}
{:name join :ns clojure.set :in [[a b] [a b names]] :doc "One map from each pair of maps in `a` and `b` that have equal values at their shared keys. `names` is a map from a key in `a` to its key in `b`." :try (set/join #{{:item 1 :n 2}} #{{:id 1 :name "tea"}} {:item :id}) :gives #{{:item 1, :n 2, :id 1, :name "tea"}}}

;; clojure.walk
{:name walk :ns clojure.walk :in [[inner outer form]] :doc "Calls `inner` with each part of a collection, and then `outer` with the new collection. It does not go deeper." :try (walk/walk inc vec '(1 2)) :gives [2 3]}
{:name postwalk :ns clojure.walk :in [[f form]] :doc "Puts `(f x)` in the place of each part of nested data. The inner parts come first, and the whole last." :try (walk/postwalk (fn [x] (if (int? x) (inc x) x)) [1 {:a 2}]) :gives [2 {:a 3}]}
{:name prewalk :ns clojure.walk :in [[f form]] :doc "As `postwalk`, but the whole comes first. Then it goes into what `f` gave." :try (walk/prewalk (fn [x] (if (map? x) (:in x) x)) {:in [{:in 1}]}) :gives [1]}
{:name postwalk-replace :ns clojure.walk :in [[m form]] :doc "Each part of nested data that is a key of `m` becomes its value. The inner parts come first." :try (walk/postwalk-replace {:a 1} [:a {:b :a}]) :gives [1 {:b 1}]}
{:name prewalk-replace :ns clojure.walk :in [[m form]] :doc "As `postwalk-replace`, but the whole comes before its parts." :try (walk/prewalk-replace {[:a] :b} [[:a] :a]) :gives [:b :a]}
{:name keywordize-keys :ns clojure.walk :in [[m]] :doc "Makes a keyword from each key that is a text, in all maps of nested data." :try (walk/keywordize-keys {"a" [{"b" 1}]}) :gives {:a [{:b 1}]}}
{:name stringify-keys :ns clojure.walk :in [[m]] :doc "Makes a text from each key that is a keyword, in all maps of nested data." :try (walk/stringify-keys {:a [{:b 1}]}) :gives {"a" [{"b" 1}]}}

;; clojure.data
{:name diff :ns clojure.data :in [[a b]] :doc "Three values: what only `a` has, what only `b` has, and what both have. A part with nothing in it is nil." :try (data/diff {:a 1 :b 2} {:a 1 :b 3}) :gives ({:b 2} {:b 3} {:a 1})}

;; clojure.math
{:name PI :ns clojure.math :kind var :in [] :doc "The number pi." :try math/PI :gives 3.141592653589793}
{:name E :ns clojure.math :kind var :in [] :doc "The number e, whose `log` is 1." :try math/E :gives 2.718281828459045}
{:name sqrt :ns clojure.math :in [[x]] :doc "The square root." :try (math/sqrt 9) :gives 3.0}
{:name cbrt :ns clojure.math :in [[x]] :doc "The cube root." :try (math/cbrt 27) :gives 3.0}
{:name pow :ns clojure.math :in [[x y]] :doc "`x` to the power of `y`." :try (math/pow 2 10) :gives 1024.0}
{:name hypot :ns clojure.math :in [[x y]] :doc "The long side of a triangle with a right angle, from its two short sides." :try (math/hypot 3 4) :gives 5.0}
{:name exp :ns clojure.math :in [[x]] :doc "The number e to the power of `x`." :try (math/exp 0) :gives 1.0}
{:name expm1 :ns clojure.math :in [[x]] :doc "`(exp x)` minus 1. It is exact also for a very small `x`." :try (math/expm1 0) :gives 0.0}
{:name log :ns clojure.math :in [[x]] :doc "The logarithm with the base e." :try (math/log 1) :gives 0.0}
{:name log10 :ns clojure.math :in [[x]] :doc "The logarithm with the base 10." :try (math/log10 1000) :gives 3.0}
{:name log1p :ns clojure.math :in [[x]] :doc "The `log` of `x` plus 1. It is exact also for a very small `x`." :try (math/log1p 0) :gives 0.0}
{:name floor :ns clojure.math :in [[x]] :doc "The next whole number below, as a float." :try (math/floor -1.5) :gives -2.0}
{:name ceil :ns clojure.math :in [[x]] :doc "The next whole number above, as a float." :try (math/ceil 1.2) :gives 2.0}
{:name round :ns clojure.math :in [[x]] :doc "The nearest whole number. From the middle, it goes up." :try [(math/round 2.5) (math/round -2.5)] :gives [3 -2]}
{:name rint :ns clojure.math :in [[x]] :doc "The nearest whole number, as a float. From the middle, it goes to the even one." :try (math/rint 2.5) :gives 2.0}
{:name signum :ns clojure.math :in [[x]] :doc "1.0 for a number above 0, -1.0 for one below 0, and 0.0 for 0." :try (math/signum -7) :gives -1.0}
{:name floor-div :ns clojure.math :in [[x y]] :doc "Divides whole numbers, and rounds down. `quot` drops what is after the point." :try [(math/floor-div -7 2) (quot -7 2)] :gives [-4 -3]}
{:name floor-mod :ns clojure.math :in [[x y]] :doc "What is left after `floor-div`. It has the sign of `y`." :try (math/floor-mod -7 2) :gives 1}
{:name to-degrees :ns clojure.math :in [[x]] :doc "An angle in degrees, from one in radians." :try (math/to-degrees math/PI) :gives 180.0}
{:name to-radians :ns clojure.math :in [[x]] :doc "An angle in radians, from one in degrees." :try (math/to-radians 180) :gives 3.141592653589793}
{:name sin :ns clojure.math :in [[x]] :doc "The sine of an angle in radians." :try (math/sin 0) :gives 0.0}
{:name cos :ns clojure.math :in [[x]] :doc "The cosine of an angle in radians." :try (math/cos 0) :gives 1.0}
{:name tan :ns clojure.math :in [[x]] :doc "The tangent of an angle in radians." :try (math/tan 0) :gives 0.0}
{:name asin :ns clojure.math :in [[x]] :doc "The angle with this sine, in radians." :try (math/asin 0) :gives 0.0}
{:name acos :ns clojure.math :in [[x]] :doc "The angle with this cosine, in radians." :try (math/acos 1) :gives 0.0}
{:name atan :ns clojure.math :in [[x]] :doc "The angle with this tangent, in radians." :try (math/atan 0) :gives 0.0}
{:name atan2 :ns clojure.math :in [[y x]] :doc "The angle to the point `x`, `y`, in radians. `y` comes first." :try (math/atan2 0 1) :gives 0.0}
{:name sinh :ns clojure.math :in [[x]] :doc "The hyperbolic sine." :try (math/sinh 0) :gives 0.0}
{:name cosh :ns clojure.math :in [[x]] :doc "The hyperbolic cosine." :try (math/cosh 0) :gives 1.0}
{:name tanh :ns clojure.math :in [[x]] :doc "The hyperbolic tangent." :try (math/tanh 0) :gives 0.0}

;; clojure.pprint
{:name pprint :ns clojure.pprint :in [[x]] :doc "Prints data on more than one line when it is long. It cannot be a function value: call it." :use (pp/pprint {:name "tea" :sizes (vec (range 40))})}
{:name print-table :ns clojure.pprint :in [[rows] [keys rows]] :doc "Prints maps as a table, with a line for each map. The columns are `keys`, or the keys of the first map. It cannot be a function value: call it." :use (pp/print-table [{:name "tea" :cents 300} {:name "bread" :cents 200}])}

;; clojure.core.async
{:name chan :ns clojure.core.async :in [[] [size-or-buffer] [size-or-buffer xf]] :doc "A channel. With a size, that many values can wait in it. With a transducer, each value goes through its steps first." :use (let [c (chan 10)] (go (>! c 1)) (<! c))}
{:name go :ns clojure.core.async :kind macro :in [[& body]] :doc "Runs its body in a task of its own, and gives a channel with the result. The task ends with the function around it." :use (<! (go (f 1)))}
{:name go-loop :ns clojure.core.async :kind macro :in [[bindings & body]] :doc "A `loop` in a `go`." :use (go-loop [n 0] (when (>! c n) (recur (inc n))))}
{:name thread :ns clojure.core.async :kind macro :in [[& body]] :doc "The same as `go`." :use (<! (thread (read-all path)))}
{:name <! :ns clojure.core.async :in [[c]] :doc "Takes a value from a channel, and waits for one. nil means that the channel is closed and empty." :use (let [x (<! c)] (if (nil? x) :closed x))}
{:name >! :ns clojure.core.async :in [[c x]] :doc "Puts a value into a channel, and waits for a free place. It gives false when the channel is closed. nil cannot go in." :use (>! c 1)}
{:name <!! :ns clojure.core.async :in [[c]] :doc "The same as `<!`." :use (<!! c)}
{:name >!! :ns clojure.core.async :in [[c x]] :doc "The same as `>!`." :use (>!! c 1)}
{:name close! :ns clojure.core.async :in [[c]] :doc "Closes a channel. The values in it can still be taken." :use (close! c)}
{:name timeout :ns clojure.core.async :in [[milliseconds]] :doc "A channel that closes after this time." :use (alts! [c (timeout 100)])}
{:name alts! :ns clojure.core.async :in [[channels & options]] :doc "Waits for the first channel that has a value, and gives `[value channel]`. `[c x]` in the list puts `x` into `c`. It knows `:priority` and `:default`." :use (let [[x from] (alts! [c (timeout 100)])] (if (= from c) x :too-late))}
{:name alts!! :ns clojure.core.async :in [[channels & options]] :doc "The same as `alts!`." :use (alts!! [c d])}
{:name offer! :ns clojure.core.async :in [[c x]] :doc "Puts a value only when it need not wait: gives true, or nil." :use (offer! c 1)}
{:name poll! :ns clojure.core.async :in [[c]] :doc "Takes a value only when it need not wait: gives the value, or nil." :use (poll! c)}
{:name put! :ns clojure.core.async :in [[c x]] :doc "Puts a value in a task of its own, and does not wait." :use (put! c 1)}
{:name buffer :ns clojure.core.async :in [[n]] :doc "Room for `n` values, in a `chan`. When it is full, `>!` waits." :use (chan (buffer 10))}
{:name sliding-buffer :ns clojure.core.async :in [[n]] :doc "Room for `n` values, in a `chan`. When it is full, the oldest value goes away." :use (chan (sliding-buffer 10))}
{:name dropping-buffer :ns clojure.core.async :in [[n]] :doc "Room for `n` values, in a `chan`. When it is full, the new value goes away." :use (chan (dropping-buffer 10))}
{:name to-chan! :ns clojure.core.async :in [[xs]] :doc "A channel with these values, which closes after them." :use (to-chan! [1 2 3])}
{:name onto-chan! :ns clojure.core.async :in [[c xs] [c xs close?]] :doc "Puts all values into a channel, and closes it. With false at the end, the channel stays open." :use (onto-chan! c [1 2 3])}
{:name into :ns clojure.core.async :in [[coll c]] :doc "A channel with one value: `coll` with all values of `c`, when `c` closes." :use (<! (a/into [] c))}
{:name pipe :ns clojure.core.async :in [[from to] [from to close?]] :doc "Moves all values from one channel to another, and closes it at the end." :use (pipe from to)}
{:name merge :ns clojure.core.async :in [[channels] [channels size]] :doc "One channel with the values of all channels. They stand in `[ ]`." :use (a/merge [c d])}
{:name pipeline :ns clojure.core.async :in [[n to xf from] [n to xf from close?]] :doc "Moves values through a transducer with `n` tasks at the same time. The order stays." :use (pipeline 4 out (map f) in)}
{:name pipeline-blocking :ns clojure.core.async :in [[n to xf from] [n to xf from close?]] :doc "The same as `pipeline`." :use (pipeline-blocking 4 out (map f) in)}
{:name mult :ns clojure.core.async :in [[c]] :doc "Gives each value of `c` to all channels from `tap`." :use (let [m (mult c)] (tap m x) (tap m y))}
{:name tap :ns clojure.core.async :in [[m c] [m c close?]] :doc "Lets a channel get each value of a `mult`." :use (tap m x)}
{:name untap :ns clojure.core.async :in [[m c]] :doc "Ends a `tap`." :use (untap m x)}
{:name pub :ns clojure.core.async :in [[c topic]] :doc "Gives each value of `c` to the channels that asked for its topic with `sub`. `(topic value)` is the topic." :use (let [p (pub c :kind)] (sub p :order x))}
{:name sub :ns clojure.core.async :in [[p topic c] [p topic c close?]] :doc "Lets a channel get the values of a `pub` with this topic." :use (sub p :order x)}
{:name unsub :ns clojure.core.async :in [[p topic c]] :doc "Ends a `sub`." :use (unsub p :order x)}
{:name Chan :ns clojure.core.async :kind type :in [] :doc "The type of a channel in a list of parameters." :use (defn numbers [c :- Chan n] (dotimes [i n] (>! c i)))}

;; Types
{:name Val :ns bloonk.core :kind type :in [] :doc "Plain data: a value whose kind is known only when the program runs. A parameter with no type has it." :use (defn sizes [xs :- (Vec Val)] :- (Vec Val) (map count xs))}
{:name Ref :ns bloonk.core :kind type :in [] :doc "The type of a `ref` in a list of parameters." :use (defn pay [money :- Ref n] (dosync (alter money - n)))}
{:name String :kind class :in [] :doc "A text, for `instance?`, `extend-type` and `extend-protocol`. In a list of parameters, write `str`." :try (instance? String "a") :gives true}
{:name Long :kind class :in [] :doc "A whole number, for `instance?`, `extend-type` and `extend-protocol`. In a list of parameters, write `i64`." :try (instance? Long 1) :gives true}
{:name Double :kind class :in [] :doc "A number with a point, for `instance?`, `extend-type` and `extend-protocol`. In a list of parameters, write `f64`." :try (instance? Double 1.5) :gives true}
{:name Number :kind class :in [] :doc "Each number, for `instance?`, `extend-type` and `extend-protocol`." :try (instance? Number 1.5) :gives true}
{:name Boolean :kind class :in [] :doc "True or false, for `instance?`, `extend-type` and `extend-protocol`. In a list of parameters, write `bool`." :try (instance? Boolean false) :gives true}
{:name Object :kind class :in [] :doc "Each value but nil, for `instance?`, `extend-type` and `extend-protocol`." :try [(instance? Object 1) (instance? Object nil)] :gives [true false]}
{:name Exception :kind class :in [] :doc "Each failure, for `catch` and `thrown?`." :try (try (nth [] 5) (catch Exception _ :none)) :gives :none}
{:name i64 :ns bloonk.core :kind type :in [] :doc "A whole number with a sign, the usual one. A number that is too big stops the program." :use (defn half [n :- i64] :- i64 (quot n 2))}
{:name u64 :ns bloonk.core :kind type :in [] :doc "A whole number that is 0 or more." :use (defn next-id [n :- u64] :- u64 (inc n))}
{:name f64 :ns bloonk.core :kind type :in [] :doc "A number with a point." :use (defn area [r :- f64] :- f64 (* 3.14 r r))}
{:name bool :ns bloonk.core :kind type :in [] :doc "`true` or `false`." :use (defn small? [n :- i64] :- bool (< n 10))}
{:name str :ns bloonk.core :kind type :in [] :doc "A text." :use (defn hi [name :- str] :- str (str "Hi, " name))}
{:name unit :ns bloonk.core :kind type :in [] :doc "No value: a function that only does something." :use (defn say [s :- str] :- unit (println s))}
{:name Vec :ns bloonk.core :kind type :in [] :doc "A vector whose items have one type." :use (defn total [xs :- (Vec i64)] :- i64 (reduce + 0 xs))}
{:name Map :ns bloonk.core :kind type :in [] :doc "A map whose keys have one type, and its values too." :use (defn age [ages :- (Map str i64) name :- str] :- i64 (get ages name 0))}
{:name Option :ns bloonk.core :kind type :in [] :doc "A value that can be missing: `(Option/Some x)` or `Option/None`." :use (defn positive [n :- i64] :- (Option i64) (if (> n 0) (Option/Some n) Option/None))}

;; Words of the REPL
{:name doc :ns clojure.repl :kind macro :in [[name]] :doc "In a REPL: what a function, a macro or a type does, and its parameters." :use (doc map)}
{:name source :ns clojure.repl :kind macro :in [[name]] :doc "In a REPL: the code of a function in your files." :use (source older)}
{:name dir :ns clojure.repl :kind macro :in [[namespace]] :doc "In a REPL: all names of a namespace." :use (dir clojure.string)}
{:name apropos :ns clojure.repl :in [[part]] :doc "In a REPL: all names that have this text in them." :use (apropos "sort")}
{:name find-doc :ns clojure.repl :in [[text]] :doc "In a REPL: the documentation of all names whose documentation has this text." :use (find-doc "lazy")}
{:name callers :ns bloonk.repl :kind macro :in [[name]] :doc "In a REPL: each place in your files that uses a function." :use (callers older)}
{:name at :ns bloonk.repl :kind macro :in [[name] [name code]] :doc "After a failure in a REPL: runs code inside of the call of this function, with its locals." :use (at price (keys item))}
{:name go-on :ns bloonk.repl :kind macro :in [[] [value]] :doc "After a failure in a REPL: goes on from that place, with your new code, or with this value for the call that failed." :use (go-on 0)}
{:name draft :ns bloonk.repl :kind macro :in [[name & body]] :doc "In a REPL: keeps a version of a `defn` of the file, and changes nothing. `compare-drafts` runs it." :use (draft price [item] (:total item))}
{:name compare-drafts :ns bloonk.repl :kind macro :in [[] [code]] :doc "In a REPL: runs this code with the functions of the file and with each draft, and shows all values. With no code, it takes the line that failed. A draft reads and writes nothing outside." :use (compare-drafts (price item))}
{:name drafts :ns bloonk.repl :in [[]] :doc "In a REPL: all drafts with their code." :use (drafts)}
{:name keep-draft :ns bloonk.repl :kind macro :in [[name number]] :doc "In a REPL: writes this draft in place of the `defn` in the file, and forgets the other drafts of the function." :use (keep-draft price 2)}
{:name drop-drafts :ns bloonk.repl :kind macro :in [[name]] :doc "In a REPL: forgets the drafts of a function." :use (drop-drafts price)}
{:name run-tests :ns bloonk.repl :in [[]] :doc "With `bloonk dev` and in editors: runs the tests of the file." :use (run-tests)}
