;; A random REPL session must give the same answers in Bloonk and in real Clojure.
;; It makes values and functions, changes them, fails, and crashes: after a crash, all of them must still be there.
;; After that come many lines that need no compiler, with each function that Clojure and Bloonk both have.
;; Usage: clojure -M test/repl.clj BLOONK SEED COUNT, or test/play.mjs in place of BLOONK for the REPL of the web page
(require '[clojure.java.io :as io]
         '[clojure.java.shell :refer [sh]]
         '[clojure.string :as str])

(let [[bloonk seed total] *command-line-args*]
  (def bloonk (.getAbsolutePath (io/file bloonk)))
  (def random (java.util.Random. (* 7919 (parse-long seed))))
  (def total (parse-long total)))

(defn below [n] (.nextInt random n))
(defn pick [xs] (nth xs (below (count xs))))

(def page? "The page has no types, and there a call that goes too deep is only a failure." (str/ends-with? bloonk "play.mjs"))
(def start (str "(defmulti m (fn [x] (cond (< x 0) :below (= x 0) 0 :else [:above (even? x)])))\n(defmethod m :default [x] x)\n(defmulti t identity)\n" (if page? "(defn crash [n] (crash (+ n 1)))\n" "(defn crash [n :- i64] :- i64 (* n 9223372036854775807))\n")))
(def crash "A typed number that is too big stops the program, and nothing can catch it." '(crash 5))

(defn number
  "`names` has the values and the functions of the session: a name, and :int, :vec or :fn."
  [names d]
  (let [of (fn [kind] (seq (keep (fn [[n k]] (when (= k kind) n)) names)))
        n #(number names (dec d))]
    ;; Most of these run with no compiler. A `let` always needs it.
    (case (if (zero? d) (below 2) (below 12))
      0 (- (below 20) 9)
      1 (if-let [xs (of :int)] (pick (vec xs)) (below 9))
      (2 3) (list (pick '[+ - *]) (n) (n))
      4 (list 'if (list '< (n) (n)) (n) (n))
      5 (if-let [fs (of :fn)] (list (pick (vec fs)) (n)) (n))
      6 (if-let [vs (of :vec)] (list 'reduce '+ (n) (pick (vec vs))) (n))
      7 (list 'let ['a (n)] (number (assoc names 'a :int) (dec d)))
      8 (list 'do (n) (n))
      9 (list (pick [:p :q]) {:p (n)} (n))
      10 (if-let [fs (of :fn)] (list 'reduce '+ 0 (list 'map (pick (vec fs)) [(n) (n)])) (n))
      11 (list 'get [(n) (n)] (below 3) (n)))))

(def tags "Only the last two have methods, so that no answer depends on the hidden order of Clojure." [:user/t0 :user/t1 :user/t2 :user/t3 :user/t4])

(defn step
  "The next lines, and the names after them."
  [names]
  (case (below 17)
    ;; A fact changes `t` and the questions.
    (14 15) (let [i (below 4) a (tags i) b (tags (+ i 1 (below (- 4 i))))]
              [[(list (pick '[derive derive underive]) a b) (list 'mapv (list 'fn '[x] (list 'isa? 'x (pick tags))) tags) (list 'count (list (pick '[parents ancestors descendants]) (pick tags)))
                (list 'mapv '(fn [x] (try (t x) (catch Exception e :failed))) tags)] names])
    16 [[(pick [(list 'defmethod 't (tags 3) '[_] (below 9)) (list 'defmethod 't (tags 4) '[_] (below 9)) (list 'prefer-method 't (tags 3) (tags 4))]) (list 't (pick tags))] names]
    ;; A new method, or another one for the same value. `f` and `g` never call `m`.
    12 (let [n (dissoc names 'm 'h)] [[(list 'defmethod 'm (pick [:below 0 [:above true] [:above false] :default]) '[x] (number (assoc n 'x :int) 2)) '(m 4) '(m -1)] (assoc names 'm :fn)])
    13 (let [n (dissoc names 'm 'h)]
         [[(list 'defn 'h (list '[x] (list 'h 'x (number (assoc n 'x :int) 1))) (list '[x y] (number (assoc n 'x :int 'y :int) 2))) '(h 3) '(h 1 2) '(mapv h [1 2] [3 4])] (assoc names 'h :fn)])
    (0 1) (let [n (pick '[a b c])] [[(list 'def n (number names 2))] (assoc names n :int)])
    2 (let [n (pick '[v w])] [[(list 'def n (vec (repeatedly (below 4) #(number names 1))))] (assoc names n :vec)])
    ;; A function calls only the functions before it, so that no change makes an endless circle.
    ;; The first call needs the compiler, and the second one does not.
    (3 4) (let [i (below 3) n (nth '[f g h] i) earlier (apply dissoc names (drop i '[f g h]))]
            [[(list 'defn n '[x] (number (assoc (dissoc earlier 'm 'h) 'x :int) 3)) (list n 3) (list n -2)] (assoc names n :fn)])
    5 [[(list '+ (number names 1) (pick ["a" nil :k]))] names]
    ;; After a crash, all values and functions must still be there.
    6 [[crash (vec (for [[n kind] names] (if (= kind :fn) (list n 1) n)))] names]
    (7 8 9 10) [[(number names 3)] names]
    11 [[(pick [[] {} nil true "a b" :k -5 1.5 '(count [1 2]) '(= 1 1) '(vec (map inc [1 2])) '((partial + 1) 2) '(if nil 1) '([4 5] 1) '({:a 1} :a) '(inc 1 2)])] names]))

(def lines (loop [out [] names {}] (if (>= (count out) total) (into out ['(def a 41) '(defn f [x] (+ x a)) crash '[a (f 1)]]) (let [[more names] (step names)] (recur (into out more) names)))))

(defn value [d]
  (case (if (zero? d) (below 5) (below 9))
    (0 1) (- (below 20) 9)
    2 (pick ["" "ab" "é x"])
    3 (pick [:a :b nil true false])
    4 (pick [0.5 -2.0])
    5 (vec (repeatedly (below 4) #(value (dec d))))
    6 (into {} (map (fn [k] [k (value (dec d))]) (pick [[] [:a] [:a :b] ["k" 1]])))
    8 (list 'if (value (dec d)) (value (dec d)) (value (dec d)))
    7 (let [[f n] (pick '[[+ 2] [- 2] [* 2] [- 1] [quot 2] [rem 2] [mod 2] [inc 1] [dec 1] [= 2] [not= 2] [< 2] [> 2] [<= 2] [>= 2] [not 1]
                          [str 2] [pr-str 1] [count 1] [get 2] [get 3] [assoc 3] [dissoc 2] [nil? 1]
                          [empty? 1] [vector? 1] [map? 1] [keyword? 1] [string? 1] [do 2]])]
        (if (zero? (below 9))
          (pick [(list 'contains? [1 2] (value 0)) (list 'first [(value 0) 1]) (list 'second [1 (value 0)]) (list 'contains? {:a 1} (value 1))])
          (cons f (repeatedly n #(value (dec d))))))))

(defn has-character?
  "Bloonk has no characters, so `(get \"ab\" 0)` is another thing there."
  [line]
  (some #(and (seq? %) (string? (second %)) ('#{get contains? first second} (first %))) (tree-seq coll? seq line)))

(def direct (vec (remove has-character? (repeatedly (* 10 total) #(value 3)))))

(def methods-lines
  "Values of a `reify` stay after new functions and after a crash, each one with the code of its line."
  (let [names {'a :int 'f :fn}
        shape (fn [names] (list 'reify 'Shape (list 'area '[_] (number names 2))))
        made (fn [] (case (below 3) 0 (shape names) 1 (list 'let ['k (number names 1)] (shape (assoc names 'k :int))) 2 (list (pick '[mk0 mk1]) (number names 1))))]
    (concat '[(defprotocol Shape (area [this]))] (map (fn [n] (list 'defn n '[x] (shape (assoc names 'x :int)))) '[mk0 mk1])
            (mapcat (fn [i] (let [n (symbol (str "s" (below 4)))] [(list 'def n (made)) (list 'area n) (list 'mapv 'area [n (made) n]) (list 'defn 'f '[x] (list '+ 'x i))])) (range 6))
            ;; The methods and the facts that come later count in an old value too.
            '[(def asks (let [k :user/t0] (reify Shape (area [_] [(isa? k :user/t3) (try (t k) (catch Exception _ :failed))])))) (area asks) (derive :user/t0 :user/t3) (area asks)]
            '[(crash 5)] (map (fn [i] (list 'try (list 'area (symbol (str "s" i))) '(catch Exception _ :failed))) (range 4)))))

(def all-lines (concat lines direct methods-lines))

(defn answer
  "What Clojure prints for a line. A failure prints nothing here, because its text goes to the other output."
  [line]
  (when (not= line crash)
    ;; These give an object in Clojure, and the name or nothing here.
    (if-let [told (when (seq? line) ({'defmethod (str "#'user/" (second line)) 'defprotocol (str "#'user/" (second line)) 'prefer-method "nil" 'underive "nil"} (first line)))]
      (try (eval line) told (catch Throwable _ nil))
      (try (pr-str (eval line)) (catch Throwable _ nil)))))

(def folder (.toFile (java.nio.file.Files/createTempDirectory "bloonk-repl" (make-array java.nio.file.attribute.FileAttribute 0))))

(spit (io/file folder "package.blood") "Package { name: \"t\" }")
(let [{:keys [exit out err]} (sh bloonk "repl" :in (str start (str/join "\n" (map pr-str all-lines)) "\n") :dir folder)
      want (binding [*ns* (create-ns 'user)] (refer-clojure) (run! eval '[(defmulti m (fn [x] (cond (< x 0) :below (= x 0) 0 :else [:above (even? x)]))) (defmethod m :default [x] x) (defmulti t identity)])
                     (into ["#'user/m" "#'user/m" "#'user/t" "#'user/crash"] (keep answer all-lines)))
      got (str/split-lines out)
      crashes (count (filter #{crash} all-lines))
      stops (count (re-seq (if page? #"go too deep" #"The program stopped") err))
      [i] (keep-indexed (fn [i [w g]] (when (not= w g) i)) (map vector (concat want [:end]) (concat got [:end])))]
  (when (or i (not= crashes stops))
    (println "line" (pr-str (nth (filterv answer all-lines) (dec i) :end)) "\n  Clojure:" (get want i :end) " Bloonk:" (get got i :end))
    (println (str/join "\n" (map pr-str all-lines)))
    (println err))
  (println (count all-lines) "lines," (count want) "answers," crashes "crashes, exit" exit (if i "DIFFERENT" "all the same"))
  (when-not i (sh "rm" "-r" (str folder)))
  (shutdown-agents)
  (System/exit (if (and (nil? i) (= crashes stops) (zero? exit)) 0 1)))
