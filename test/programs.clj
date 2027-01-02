;; Random whole programs must mean the same in Bloonk and in real Clojure.
;; They have structs, enums, typed failures, services, layers, tasks, and functions with and without types.
;; Usage: clojure -M test/programs.clj BLOONK SEED COUNT
(require '[clojure.java.io :as io]
         '[clojure.java.shell :refer [sh]]
         '[clojure.string :as str])

(def ^:dynamic *random* nil)
(defn below [n] (.nextInt ^java.util.Random *random* n))
(defn pick [xs] (nth xs (below (count xs))))
(defn chance [n] (zero? (below n)))
(defn some-of [low high f] (vec (repeatedly (+ low (below (inc (- high low)))) f)))
(defn mix [xs] (let [xs (java.util.ArrayList. ^java.util.Collection xs)] (java.util.Collections/shuffle xs *random*) (vec xs)))

(load-file (str (.getParent (io/file *file*)) "/programs/make.clj"))
(load-file (str (.getParent (io/file *file*)) "/programs/mean.clj"))

(def folder (.toFile (java.nio.file.Files/createTempDirectory "bloonk-programs" (make-array java.nio.file.attribute.FileAttribute 0))))

(defn before "Each second program uses the one before it." [n] (when (odd? n) (dec n)))

(defn write-main [ns]
  (spit (io/file folder "main.bloonk")
        (str "(ns random.main (:require " (str/join " " (map #(str "[random.p" % "]") ns)) "))\n(defn main []\n"
             (str/join (map #(str "  (println \"program\" " % ")\n  (random.p" % "/run)\n") ns)) "  nil)\n")))

(defn in-bloonk
  "What each program prints, by its number. A refused program is taken out with the one that uses it, and the others run."
  [bloonk ns]
  (loop [left (vec ns) refused {}]
    (write-main left)
    (let [{:keys [exit out err]} (if (seq left) (sh bloonk "run" (str (io/file folder "main.bloonk"))) {:exit 0 :out ""})
          bad (filter (set left) (map (comp parse-long second) (re-seq #"/p(\d+)\.bloo" (str out err))))]
      (if (or (zero? exit) (empty? bad))
        [(into {} (map (fn [part] (let [[n & lines] (str/split-lines part)] [(parse-long n) lines])) (rest (str/split out #"(?m)^program "))))
         (cond-> refused (not (zero? exit)) (assoc :all (str out err)))]
        (recur (vec (remove #(or (some #{%} bad) (some #{(before %)} bad)) left)) (assoc refused (vec (distinct bad)) (str out err)))))))

(defn parts
  "The lines of each call: what it printed, and then its name with its result."
  [lines]
  (loop [out [] part [] [line & more] lines]
    (cond (nil? line) (cond-> out (seq part) (conj part))
          (re-find #"^(prev/)?(f|again-)\d+ " line) (recur (conj out (conj part line)) [] more)
          :else (recur out (conj part line) more))))

(defn stricter?
  "True when Bloonk stopped at a wrong value that Clojure let through. A place with a type does that."
  [want got]
  (and (str/ends-with? (peek got) " :failed") (= (pop got) (take (count (pop got)) want))))

(let [[bloonk seed total] *command-line-args*
      first-seed (* 1000 (parse-long seed))
      ns (range first-seed (+ first-seed (parse-long total)))
      programs (reduce (fn [all n] (assoc all n (program n (get all (before n))))) {} ns)
      file-ns (fn [n] (symbol (str "random.p" n)))
      _ (spit (io/file folder "package.blood") "Package { name: \"random\" }")
      _ (doseq [n ns] (spit (io/file folder (str "p" n ".bloonk"))
                            (str/join "\n" (map pr-str (cons (concat (list 'ns (file-ns n)) (when (before n) [(list :require [(file-ns (before n)) :as 'prev])])) (:forms (programs n)))))))
      [got refused] (in-bloonk (.getAbsolutePath (io/file bloonk)) ns)
      ran (set (keys got))
      wants (into {} (mapv (fn [n] [n (in-clojure (file-ns n) (:forms (programs n)) (some-> (before n) file-ns))]) ns))
      calls (for [n ns :when (ran n)
                  :let [w (parts (wants n)) g (parts (got n))]
                  i (range (max (count w) (count g)))]
              {:n n :want (get w i) :got (get g i ["nothing"]) :wrong (:wrong (programs n))})
      {same true other false} (group-by #(= (:want %) (:got %)) calls)
      {strict true different false} (group-by #(boolean (and (:wrong %) (stricter? (:want %) (:got %)))) other)]
  (doseq [[n text] refused] (println "REFUSED" n) (println text))
  (doseq [{:keys [n want got]} different] (println "DIFFERENT" n) (println "   Clojure:" want) (println "   Bloonk: " got))
  (println total "random programs with" (count calls) "calls:" (count (filter #(str/ends-with? (peek (:want %)) " :failed") same)) "fail in both,"
           (count strict) "fail only in Bloonk because of a type," (count different) "are different." (count (filter int? (flatten (keys refused)))) "programs are refused," (- (count ns) (count ran)) "did not run, in" (str folder))
  (shutdown-agents)
  (System/exit (if (and (empty? refused) (empty? different)) 0 1)))
