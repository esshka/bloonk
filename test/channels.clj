;; Random programs with channels must mean the same in Bloonk and with the real `core.async`.
;; Makes COUNT programs from the number SEED. Each one gives the same answer in each order of its tasks.
;; Usage: clojure -Sdeps '{:deps {org.clojure/core.async {:mvn/version "1.6.681"}}}' -M test/channels.clj BLOONK SEED COUNT,
;; or test/play.mjs in place of BLOONK for the REPL of the web page. With `wasm` at the end, it builds for WebAssembly.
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
(defn steps
  "A transducer. In an `identity`, it is a function value for the compiler, and not steps in the call."
  []
  (let [one #(pick ['(map (fn [x] [x x])) '(map str) '(filter number?) '(remove number?) '(keep #{1 2 "a" 7}) '(mapcat (fn [x] [x 1 x])) '(distinct) '(dedupe)
                    '(take-while number?) '(drop-while number?) '(partition-by number?) '(map-indexed vector) '(interpose :then) '(comp (partition-all 3) cat)
                    '(halt-when #{7 [1 2]}) '(halt-when string? (fn [_ x] x)) '(halt-when (fn [x] (= x 2)) nil)
                    (list 'take (upto 5)) (list 'drop (upto 4)) (list 'partition-all (inc (upto 4))) (list 'take-nth (inc (upto 3)))])
        all (let [xs (vec (repeatedly (inc (upto 3)) one))] (if (next xs) (cons 'comp xs) (first xs)))]
    (if (chance 2) all (list 'identity all))))
(defn room [] (pick [1 1 2 3 8 (list (pick ['a/buffer 'a/sliding-buffer 'a/dropping-buffer]) (inc (upto 4)))]))
(defn chan-form [] (pick ['(chan) '(chan) '(chan 1) '(chan 2) '(chan 7)]))
(defn chan-form-closed [] '(let [c (chan 2)] (close! c) c))
(defn values [n] (vec (repeatedly n #(pick [1 2 3 -4 7 "a" :k [1 2] {:a 1}]))))

(defn from-list
  "A task that puts `xs` into `c`, one after another."
  [c xs ends?]
  (let [end (when ends? [(list 'close! c)])]
    (pick [`(~'go (~'doseq [~'x ~xs] (~'>! ~c ~'x)) ~@end)
           `(~'go ~@(map (fn [x] (list '>! c x)) xs) ~@end)
           `(~'go-loop [~'xs ~xs] (~'if (~'empty? ~'xs) ~(if ends? (list 'close! c) nil) (~'do (~'>! ~c (~'first ~'xs)) (~'recur (~'rest ~'xs)))))])))

(defn stage
  "A task that takes from `in` until it is closed, and puts what `step` says into `out`. With `keeps-all?`, each
  value goes on, so that a reader gets some from a source that never ends."
  [in out keeps-all?]
  (let [step (pick [`(~'>! ~out ~'x) `(~'>! ~out [~'x ~'x]) `(~'do (~'>! ~out ~'x) (~'>! ~out :more))
                    (if keeps-all? `(~'>! ~out [:one ~'x]) `(~'when (~'number? ~'x) (~'>! ~out ~'x))) `(~'>! ~out (~'str ~'x))
                    `(~'let [~'r (~'go [~'x 1])] (~'>! ~out (~'<! ~'r)))])
        take-one (pick [`(~'<! ~in) `(~'first (~'alts! [~in])) `(~'let [~'t (~'timeout 60000)] (~'first (~'alts! [~in ~'t] :priority true)))])]
    `(~'go-loop [] (~'let [~'x ~take-one] (~'if (~'nil? ~'x) (~'close! ~out) (~'do ~step (~'recur)))))))

(defn read-all
  "All values of `c`, and how many there are."
  [c]
  `(~'loop [~'all [] ~'n 0] (~'let [~'x (~'<!! ~c)] (~'if (~'nil? ~'x) [~'all ~'n] (~'recur (~'conj ~'all ~'x) (~'inc ~'n))))))
(defn read-some [c n] (vec (repeat n (list '<!! c))))

(defn pipeline []
  (let [names (mapv #(symbol (str "c" %)) (range (inc (upto 4))))
        for-ever? (chance 4)
        source (if for-ever? `(~'go-loop [~'i 0] (~'>! ~(first names) ~'i) (~'recur (~'inc ~'i))) (from-list (first names) (values (upto 9)) true))
        reads-all? (and (not for-ever?) (not (chance 4)))
        steps (shuffle (cons source (map #(stage %1 %2 for-ever?) names (rest names))))]
    `(~'let [~@(mapcat (fn [n] [n (chan-form)]) names)]
       ~@steps
       ~(if reads-all? (read-all (last names)) (read-some (last names) (upto 4))))))

(defn many-to-one []
  (let [parts (vec (repeatedly (inc (upto 5)) #(values (upto 4))))
        n (count (apply concat parts))]
    `(~'let [~'c ~(chan-form)]
       ~@(map #(from-list 'c % false) parts)
       (~'frequencies ~(read-some 'c n)))))

(defn results []
  (let [n (inc (upto 4)) names (mapv #(symbol (str "r" %)) (range n))
        body #(pick [`(~'+ 1 ~(upto 9)) nil :k `(~'do (~'<! (~'timeout ~(upto 4))) ~(upto 9)) `(~'<! (~'go (~'<! (~'go ~(upto 9)))))
                     `(~'let [~'c (~'chan 1)] (~'>! ~'c 5) (~'close! ~'c) [(~'<! ~'c) (~'<! ~'c) (~'>! ~'c 1)])])]
    `(~'let [~@(mapcat (fn [n] [n (let [b (body)] (list (if (re-find #"[<>]!" (pr-str b)) 'go (pick ['go 'thread])) b))]) names)]
       ~(vec (mapcat (fn [n] [(list '<!! n) (list '<!! n)]) names)))))

(defn choices []
  (pick [`(~'let [~'c (~'chan) ~'d (~'chan 1) [~'v ~'p] (~'alts!! [~'c [~'d ~(upto 9)]])] [~'v (~'= ~'p ~'d) (~'= ~'p ~'c) (~'<!! ~'d)])
         `(~'let [~'c (~'chan 1) ~'d (~'chan 1)] (~'>!! ~'c 1) (~'>!! ~'d 2) [(~'first (~'alts!! [~'d ~'c] :priority true)) (~'first (~'alts!! [~'d ~'c] :priority true))])
         `(~'let [~'c (~'chan)] (~'alts!! [~'c] :default ~(upto 9)))
         `(~'let [~'c ~(chan-form)] (~'close! ~'c) (~'close! ~'c) [(~'>!! ~'c 1) (~'<!! ~'c) (~'first (~'alts!! [~'c] :default 3)) (~'first (~'alts!! [[~'c 1]]))])
         `(~'let [~'c (~'chan) ~'t (~'timeout ~(upto 9)) [~'v ~'p] (~'alts!! [~'c ~'t])] [~'v (~'= ~'p ~'t)])
         ;; What waits in a channel comes out after the end.
         `(~'let [~'c (~'chan 3)] (~'>!! ~'c 1) (~'>!! ~'c 2) (~'close! ~'c) ~(read-all 'c))
         ;; A question with its answer.
         `(~'let [~'ask (~'chan) ~'answer (~'chan)]
            (~'go-loop [~'n ~(upto 9)] (~'when-let [~'q (~'<! ~'ask)] (~'>! ~'answer (~'+ ~'n ~'q)) (~'recur (~'inc ~'n))))
            (~'mapv (~'fn [~'i] (~'>!! ~'ask ~'i) (~'<!! ~'answer)) [1 2 3]))]))

(defn step-form []
  (pick ['(map (fn [x] [x x])) '(map str) '(filter number?) '(remove number?) '(keep #{1 2 "a" 7}) '(mapcat (fn [x] [x 1 x]))
         '(comp (filter number?) (map inc) (remove even?)) '(comp (map str) (mapcat (fn [s] [s :then])))]))

(defn helpers
  "The functions that make tasks of their own."
  []
  (let [xs (values (upto 9)) n (inc (upto 4))]
    (pick [`(~'let [~'c (~'chan (~(pick ['a/sliding-buffer 'a/dropping-buffer 'a/buffer]) 9))] ~@(map (fn [x] (list '>!! 'c x)) xs) (~'close! ~'c) ~(read-all 'c))
           `(~'let [~'c (~'chan (~(pick ['a/sliding-buffer 'a/dropping-buffer]) ~n))] ~@(map (fn [x] (list '>!! 'c x)) xs) (~'close! ~'c) ~(read-all 'c))
           `(~'let [~'c (~'chan ~n)]
              [~@(repeatedly (upto 9) #(pick ['(a/offer! c 1) '(a/offer! c :k) '(a/poll! c)])) (~'close! ~'c) (~'a/offer! ~'c 5) (~'a/poll! ~'c)])
           `(~'let [~'from (~'a/to-chan! ~xs) ~'to ~(chan-form)] (~'a/pipe ~'from ~'to) ~(read-all 'to))
           `(~'<!! (~'a/into ~(pick [[] #{} [:first]]) (~'a/to-chan! ~xs)))
           `(~'frequencies (~'<!! (~'a/into [] (~'a/merge [(~'a/to-chan! ~xs) (~'a/to-chan! ~(values (upto 5))) ~(chan-form-closed)] ~@(when (chance 2) [n])))))
           `(~'let [~'to ~(chan-form)] (~(pick ['a/pipeline 'a/pipeline-blocking]) ~n ~'to ~(step-form) (~'a/to-chan! ~xs)) ~(read-all 'to))
           `(~'let [~'to (~'chan 99)] (~'<!! (~'a/pipeline ~n ~'to ~(step-form) (~'a/to-chan! ~xs) false)) (~'>!! ~'to :last) (~'close! ~'to) ~(read-all 'to))
           `(~'let [~'c ~(chan-form)] (~'a/onto-chan! ~'c ~xs) ~(read-all 'c))
           `(~'let [~'c (~'chan 99)] (~'<!! (~'a/onto-chan! ~'c ~xs false)) (~'a/put! ~'c :last) (~'close! ~'c) ~(read-all 'c))
           ;; A `put!` keeps its place, also after the end of the channel.
           `(~'let [~'c ~(chan-form)] [~@(map (fn [x] (list 'a/put! 'c x)) xs) ~@(when (chance 2) ['(a/poll! c)]) (~'close! ~'c) (~'a/put! ~'c 5) ~(read-all 'c)])])))

(defn flows
  "Channels with a transducer."
  []
  (let [xs (values (upto 9)) n (inc (upto 4)) fixed #(list 'chan (inc (upto 4)) (steps))]
    (pick [;; No step waits, so each answer shows what is in the channel then.
           `(~'let [~'c (~'chan ~(room) ~(steps))]
              [~@(repeatedly (+ 3 (upto 9)) #(pick [(list 'a/offer! 'c (first (values 1))) (list (pick ['a/offer! 'a/put!]) 'c (first (values 1))) '(a/poll! c) '(first (alts!! [c] :default :none))
                                                   (list 'first (list 'alts!! [['c (first (values 1))]] :default :full)) '(first (alts!! [[c 1] c] :priority true :default 0))]))
               (~'close! ~'c) (~'a/poll! ~'c) (~'a/offer! ~'c 5) ~@(when (chance 2) ['(a/poll! c)]) ~(read-all 'c)])
           `(~'let [~'c ~(fixed)] ~(from-list 'c xs true) ~(read-all 'c))
           `(~'let [~'c ~(fixed)] ~(from-list 'c xs true) [(~'<!! ~'c) (~'first (~'alts!! [~'c])) ~(read-all 'c)])
           `(~'let [~'c (~'chan) ~'d ~(fixed) ~'e ~(fixed)] ~(stage 'd 'e false) ~(from-list 'c xs true) (~'a/pipe ~'c ~'d) ~(read-all 'e))
           `(~'let [~'c ~(fixed)] (~'a/onto-chan! ~'c ~xs) (~'<!! (~'a/into [] ~'c)))
           `(~'let [~'c ~(fixed) ~'to ~(fixed)] (~'a/pipeline ~n ~'to ~(steps) ~'c) ~(from-list 'c xs true) ~(read-all 'to))
           ;; A step that says `reduced` lets all go on who wait.
           `(~'let [~'c (~'chan 1 (~'take ~n)) ~'d (~'chan 9)]
              ~@(repeat 3 '(go (doseq [i [1 1 1]] (>! c i)) (>! d :done)))
              [~(read-all 'c) (~'<!! ~'d) (~'<!! ~'d) (~'<!! ~'d) (~'>!! ~'c 1)])
           `(~'let [~'c ~(chan-form) ~'m (~'a/mult ~'c) ~'x (~'a/tap ~'m ~(fixed)) ~'y (~'a/tap ~'m ~(fixed)) ~'r (~'a/into [] ~'x) ~'s (~'a/into [] ~'y)]
              ~(from-list 'c xs true)
              [(~'<!! ~'r) (~'<!! ~'s)])])))

(defn taps
  "`mult` and `pub`."
  []
  (let [xs (values (upto 9)) n (inc (upto 4))]
    (pick [;; Each tap gets each value. The readers run at the same time, or one after another with enough room.
           `(~'let [~'c ~(chan-form) ~'m (~'a/mult ~'c) ~@(mapcat (fn [i] [(symbol (str "t" i)) `(~'a/tap ~'m ~(chan-form))]) (range n)) ~'closed (~'chan)]
              ~@(when (chance 2) ['(a/tap m closed) '(close! closed)])
              ~@(when (chance 2) ['(a/untap m t0) '(close! t0)])
              (~'let [~@(mapcat (fn [i] [(symbol (str "r" i)) `(~'a/into [] ~(symbol (str "t" i)))]) (range n))]
                ~(from-list 'c xs true)
                ~(mapv (fn [i] (list '<!! (symbol (str "r" i)))) (shuffle (range n)))))
           ;; The readers of two topics come in another order than the values.
           `(~'let [~'c ~(chan-form) ~'p (~'a/pub ~'c ~(pick ['number? '(fn [x] (number? x))])) ~'yes (~'a/sub ~'p true ~(chan-form)) ~'no (~'a/sub ~'p false ~(chan-form)) ~'all (~'chan 9)]
              ~@(when (chance 3) ['(a/sub p true all)])
              ~@(when (chance 3) ['(a/sub p 5 all false) '(a/unsub p false no) '(close! no)])
              ~(from-list 'c (vec (concat (filter number? xs) (remove number? xs))) true)
              (~'let [~'r (~'a/into [] ~'yes) ~'s (~'a/into [] ~'no)] [(~'<!! ~'r) (~'<!! ~'s) (~'close! ~'all) (~'<!! (~'a/into [] ~'all))]))
           ;; A slow reader of one topic does not stop the other one, up to its next value.
           `(~'let [~'c (~'chan) ~'p (~'a/pub ~'c :k) ~'x (~'chan) ~'y (~'chan)]
              (~'a/sub ~'p 1 ~'x) (~'a/sub ~'p 2 ~'y ~(chance 2))
              (~'go ~@(map (fn [v] (list '>! 'c v)) (pick [[{:k 1} {:k 3} {:k 2 :v 5}] [{:k 2 :v 1} {:k 1}] [{:k 1 :v 7} {:k 2}]])) (~'close! ~'c))
              [(~'<!! ~'y) (~'<!! ~'x) (~'<!! ~'x)])])))

(def late-halts
  "A `halt-when` that ends after the last value, and a step after it that still has an item. Nobody waits at the `close!`: in
  Clojure, such a reader can get `nil` before that item."
  (vec (for [halt '[(halt-when even?) (halt-when even? (fn [_ x] x))]
             end '[(partition-all 2) (identity (partition-all 2))]
             x [(let [steps (list 'comp '(partition-all 9) 'cat halt end)]
                  `(~'let [~'c (~'chan 9 ~steps)] ~@(map (fn [x] (list '>!! 'c x)) [1 3 5 4]) (~'close! ~'c) ~(read-all 'c)))
                (let [steps (list 'comp 'cat '(partition-all 9) 'cat halt end)]
                  `(~'let [~'c (~'chan 9) ~'to (~'chan 9)] (~'>!! ~'c [1 3 5 4]) (~'close! ~'c) (~'a/pipeline 1 ~'to ~steps ~'c) ~(read-all 'to)))]]
         x)))

(def programs (into late-halts (repeatedly total #((pick [pipeline pipeline pipeline many-to-one results choices helpers helpers helpers taps taps taps flows flows flows flows])))))

(def lib '[clojure.core.async :as a :refer [chan go go-loop thread >! <! >!! <!! close! timeout alts! alts!!]])

;; Only once, because the programs run at the same time.
(binding [*ns* (create-ns 'random.channels)]
  (refer-clojure)
  (require lib))

(defn in-clojure [x]
  (binding [*ns* (create-ns 'random.channels)]
    (let [out (deref (future (try (eval x) (catch Throwable e [:failed (str e)]))) 20000 :hangs)]
      (if (and (vector? out) (= :default (second out))) [(first out) :default] out))))

(def folder (.toFile (java.nio.file.Files/createTempDirectory "bloonk-channels" (make-array java.nio.file.attribute.FileAttribute 0))))

(defn in-bloonk [xs]
  (let [file (io/file folder "channels.bloonk")
        code (map-indexed (fn [i x] (str "(defn p" i " [] {:needs [std.tasks.Tasks]}\n  " (pr-str x) ")\n")) xs)
        lines (map (fn [i] (str "  (println (pr-str (try (p" i ") (catch Exception e [:failed (ex-message e)]))))\n")) (range (count xs)))]
    (spit (io/file folder "package.blood") "Package { name: \"random\" }")
    (spit file (str "(ns random.main (:require " (pr-str lib) "))\n" (str/join code) "(defn main []\n" (str/join lines) ")\n"))
    (if (= "wasm" (nth *command-line-args* 3 nil))
      (let [built (sh bloonk "build" (.getPath file) "--target" "wasm" "-o" (str folder "/out.wasm"))]
        (if (zero? (:exit built)) (sh "node" "test/wasm.mjs" (str folder "/out.wasm")) built))
      (sh bloonk "run" (.getPath file)))))

(defn on-the-page [xs]
  (let [line (fn [x] (pr-str (list 'try x '(catch Exception e [:failed (ex-message e)]))))]
    (update (sh bloonk "repl" :in (str/join "\n" (list* (str "(require '" (pr-str lib) ")") (map line xs)))) :out str/replace-first "nil\n" "")))

(let [{:keys [exit out err]} ((if (str/ends-with? bloonk "play.mjs") on-the-page in-bloonk) programs)
      want (vec (pmap in-clojure programs))
      got (if (zero? exit) (mapv edn/read-string (str/split-lines out)) [])
      wrong (when (zero? exit) (remove (fn [i] (= (want i) (get got i ::nothing))) (range (count programs))))]
  (when-not (zero? exit) (println "Bloonk refused the program in" (str folder)) (println out err))
  (doseq [i (take 5 wrong)]
    (println "DIFFERENT, seed" seed "number" i)
    (println "  " (pr-str (programs i)))
    (println "   Clojure:" (pr-str (want i)) " Bloonk:" (pr-str (get got i ::nothing))))
  (println (count programs) "random programs with channels," (count wrong) "are different")
  (shutdown-agents)
  (System/exit (if (and (zero? exit) (empty? wrong)) 0 1)))
