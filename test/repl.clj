;; A random REPL session must give the same answers in Bloonk and in real Clojure.
;; It makes values and functions, changes them, fails, and crashes: after a crash, all of them must still be there.
;; Usage: clojure -M test/repl.clj BLOONK SEED COUNT
(require '[clojure.java.io :as io]
         '[clojure.java.shell :refer [sh]]
         '[clojure.string :as str])

(let [[bloonk seed total] *command-line-args*]
  (def bloonk (.getAbsolutePath (io/file bloonk)))
  (def random (java.util.Random. (* 7919 (parse-long seed))))
  (def total (parse-long total)))

(defn below [n] (.nextInt random n))
(defn pick [xs] (nth xs (below (count xs))))

(def crash "A typed number that is too big stops the program, and nothing can catch it." '(crash 5))

(defn number
  "`names` has the values and the functions of the session: a name, and :int, :vec or :fn."
  [names d]
  (let [of (fn [kind] (seq (keep (fn [[n k]] (when (= k kind) n)) names)))
        n #(number names (dec d))]
    (case (if (zero? d) (below 2) (below 8))
      0 (- (below 20) 9)
      1 (if-let [xs (of :int)] (pick (vec xs)) (below 9))
      (2 3) (list (pick '[+ - *]) (n) (n))
      4 (list 'if (list '< (n) (n)) (n) (n))
      5 (if-let [fs (of :fn)] (list (pick (vec fs)) (n)) (n))
      6 (if-let [vs (of :vec)] (list 'reduce '+ (n) (pick (vec vs))) (n))
      7 (list 'let ['a (n)] (number (assoc names 'a :int) (dec d))))))

(defn step
  "The next line, and the names after it."
  [names]
  (case (below 9)
    (0 1) (let [n (pick '[a b c])] [(list 'def n (number names 2)) (assoc names n :int)])
    2 (let [n (pick '[v w])] [(list 'def n (vec (repeatedly (below 4) #(number names 1)))) (assoc names n :vec)])
    ;; A function calls only the functions before it, so that no change makes an endless circle.
    (3 4) (let [i (below 3) n (nth '[f g h] i) earlier (apply dissoc names (drop i '[f g h]))]
            [(list 'defn n '[x] (number (assoc earlier 'x :int) 3)) (assoc names n :fn)])
    5 [(list '+ (number names 1) (pick ["a" nil :k])) names]
    6 [(if (zero? (below 3)) crash {:n (number names 2) :s "é\"$x"}) names]
    (7 8) [(number names 3) names]))

(def lines (loop [out [] names {}] (if (= (count out) total) out (let [[line names] (step names)] (recur (conj out line) names)))))

(defn answer
  "What Clojure prints for a line. A failure prints nothing here, because its text goes to the other output."
  [line]
  (when (not= line crash)
    (try (pr-str (eval line)) (catch Throwable _ nil))))

(def folder (.toFile (java.nio.file.Files/createTempDirectory "bloonk-repl" (make-array java.nio.file.attribute.FileAttribute 0))))

(spit (io/file folder "package.blood") "Package { name: \"t\" }")
(let [start "(defn crash [n :- i64] :- i64 (* n 9223372036854775807))\n"
      {:keys [exit out err]} (sh bloonk "repl" :in (str start (str/join "\n" (map pr-str lines)) "\n") :dir folder)
      want (binding [*ns* (create-ns 'user)] (refer-clojure) (into ["#'user/crash"] (keep answer lines)))
      got (str/split-lines out)
      crashes (count (filter #{crash} lines))
      stops (count (re-seq #"The program stopped" err))
      [i] (keep-indexed (fn [i [w g]] (when (not= w g) i)) (map vector (concat want [:end]) (concat got [:end])))]
  (when (or i (not= crashes stops))
    (println "answer" i "Clojure:" (get want i :end) " Bloonk:" (get got i :end))
    (println (str/join "\n" (map pr-str lines)))
    (println err))
  (println total "lines," (count want) "answers," crashes "crashes, exit" exit (if i "DIFFERENT" "all the same"))
  (when-not i (sh "rm" "-r" (str folder)))
  (shutdown-agents)
  (System/exit (if (and (nil? i) (= crashes stops) (zero? exit)) 0 1)))
