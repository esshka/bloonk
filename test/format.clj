;; Random calls of `format` must give the same text in Bloonk and in real Clojure.
;; Usage: clojure -M test/format.clj BLOONK SEED COUNT
(require '[clojure.java.io :as io]
         '[clojure.java.shell :refer [sh]]
         '[clojure.string :as str])

(let [[bloonk seed total] *command-line-args*]
  (def bloonk (.getAbsolutePath (io/file bloonk)))
  (def random (java.util.Random. (* 7919 (parse-long seed))))
  (def total (parse-long total)))

(defn below [n] (.nextInt random n))
(defn pick [xs] (nth xs (below (count xs))))

(defn float-value []
  (case (below 5)
    0 (/ (- (below 2000) 1000) 8.0)
    1 (/ (- (below 200000) 100000) 1e4)
    2 (* (- (.nextDouble random) 0.5) (Math/pow 10 (- (below 28) 8)))
    3 (pick [0.0 -0.0 999.5 0.5 1.5 0.95 9.995 99.9999999 1e22 1e-10 0.001])
    4 (/ (below 1000000) 1000.0)))

(defn call []
  (let [kind (pick ["f" "f" "f" "e" "E" "d" "x" "X" "o" "s" "S" "b" "B"])
        flags (str/join (take (pick [0 0 1 1 2]) (sort-by (fn [_] (below 99)) ["-" "+" " " "0" ","])))
        digits (if (#{"d" "x" "X" "o"} kind) "" (pick ["" ".0" ".1" ".2" ".5" ".12"]))]
    [(str "<%" flags (pick ["" "" "3" "8" "14"]) digits kind ">")
     (cond (zero? (below 12)) (pick [nil nil "a" 1 1.5])
           (#{"f" "e" "E"} kind) (float-value)
           (#{"d" "x" "X" "o"} kind) (pick [0 5 -5 (- (.nextLong random)) (- (below 100000) 50000)])
           :else (pick ["ab" nil :k "héé" true false 12 [1 "a" nil]]))]))

(def calls (vec (repeatedly total call)))
(def folder (.toFile (java.nio.file.Files/createTempDirectory "bloonk-format" (make-array java.nio.file.attribute.FileAttribute 0))))

(spit (io/file folder "package.blood") "Package { name: \"t\" }")
(spit (io/file folder "main.bloonk")
      "(ns t.main (:require [clojure.edn :as edn]))
       (defn main [& args]
         (doseq [[f x] (edn/read-string (first args))] (println (pr-str (try (format f x) (catch Exception _ :failed))))))")
(let [{:keys [exit out err]} (sh bloonk "run" (str (io/file folder "main.bloonk")) "--" (pr-str calls))
      want (mapv (fn [[f x]] (pr-str (try (format f x) (catch Exception _ :failed)))) calls)
      got (str/split-lines out)
      wrong (remove (fn [i] (= (want i) (get got i))) (range total))]
  (when-not (zero? exit) (println err))
  (doseq [i (take 5 wrong)] (println "DIFFERENT" (pr-str (calls i)) "\n  Clojure:" (want i) " Bloonk:" (get got i)))
  (println total "random calls of format," (count (filter #{":failed"} want)) "of them fail," (count wrong) "are different")
  (sh "rm" "-r" (str folder))
  (shutdown-agents)
  (System/exit (if (and (zero? exit) (empty? wrong)) 0 1)))
