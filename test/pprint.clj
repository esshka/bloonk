;; `pprint` and `print-table` must print the same letters in Bloonk and in real Clojure.
;; Makes COUNT values from the number SEED.
;; Usage: clojure -M test/pprint.clj BLOONK SEED COUNT, or test/play.mjs in place of BLOONK for the REPL of the web page
(require '[clojure.java.io :as io]
         '[clojure.java.shell :refer [sh]]
         '[clojure.pprint :as pp]
         '[clojure.string :as str])

(set! *print-namespace-maps* false)
(let [[bloonk seed total] *command-line-args*]
  (def bloonk (.getAbsolutePath (io/file bloonk)))
  (def random (java.util.Random. (parse-long seed)))
  (def total (parse-long total)))

(defn n [k] (.nextInt random k))
(defn word [most] (apply str (repeatedly (inc (n most)) #(char (+ 97 (n 26))))))

;; Clojure prints a map with more than 8 keys, and each set, in another order.
(defn value [d]
  (if (or (zero? d) (zero? (n 5)))
    (case (n 7) 0 (n 1000) 1 (keyword (word 12)) 2 (apply str (repeat (n 30) "x")) 3 nil 4 'sym 5 1.5 6 (str (word 5) "\n\"" (word 3)))
    (case (n 6)
      0 (vec (repeatedly (n 9) #(value (dec d))))
      1 (apply list (repeatedly (n 9) #(value (dec d))))
      2 (into (array-map) (repeatedly (n 7) (fn [] [(if (zero? (n 6)) (value (dec d)) (keyword (str "k" (n 100)))) (value (dec d))])))
      3 (into (array-map) (repeatedly (n 5) (fn [] [(keyword (word 40)) (value (dec d))])))
      4 (list (nth ['quote 'var 'clojure.core/deref 'clojure.core/unquote] (n 4)) (value (dec d)))
      5 #{(value (dec d))})))

(defn table []
  (let [ks (map #(keyword (str "k" %)) (range (inc (n 4))))]
    (vec (repeatedly (n 5) (fn [] (into (array-map) (keep (fn [k] (when (pos? (n 6)) [k (value (n 2))])) ks)))))))

(def edges [(vec (range 40)) {:a 1} [] {} () nil "a\nb" #{} [[]] {{} {}} (into (array-map) (map (fn [i] [i (vec (range i))]) (range 8))) (reduce (fn [x _] [x 1]) [] (range 60))])
(def calls (vec (concat (map (fn [x] ['pp/pprint x]) edges)
                        (repeatedly (quot total 5) (fn [] (if (zero? (n 3)) ['pp/print-table (vec (take (inc (n 3)) [:k1 :k0 :no])) (table)] ['pp/print-table (table)])))
                        (repeatedly total (fn [] ['pp/pprint (value (inc (n 5)))])))))

(defn code [[f & xs]] (str "(" f (apply str (map (fn [x] (str " '" (pr-str x))) xs)) ")"))
(defn in-clojure [[f & xs]] (with-out-str (apply (if (= f 'pp/pprint) pp/pprint pp/print-table) xs)))

(def end "=====")
(defn in-bloonk []
  (let [folder (.toFile (java.nio.file.Files/createTempDirectory "bloonk-pprint" (make-array java.nio.file.attribute.FileAttribute 0)))
        file (io/file folder "main.bloonk")
        parts (partition-all 50 calls)
        needs "{:needs [std.sys.Stdio] :fails [std.sys.IoError]}"]
    (spit (io/file folder "package.blood") "Package { name: \"t\" }")
    (spit file (str "(ns t.main (:require [clojure.pprint :as pp]))\n"
                    (str/join (map-indexed (fn [i part] (str "(defn part" i " [] " needs "\n" (str/join (map #(str "  " (code %) "\n  (println \"" end "\")\n") part)) ")\n")) parts))
                    "(defn main [] " needs " " (str/join " " (map #(str "(part" % ")") (range (count parts)))) ")\n"))
    (sh bloonk "run" (.getPath file))))
(defn on-the-page []
  (update (sh bloonk "repl" :in (str/join "\n" (cons "(require '[clojure.pprint :as pp])" (map #(str "(do " (code %) " '" end ")") calls))))
          :out str/replace-first "nil\n" ""))

(let [{:keys [out err]} (if (str/ends-with? bloonk "play.mjs") (on-the-page) (in-bloonk))
      got (str/split out (re-pattern (str end "\n")))
      wrong (remove (fn [i] (= (in-clojure (calls i)) (get got i))) (range (count calls)))]
  (when (seq err) (println err))
  (doseq [i (take 3 wrong)]
    (println "seed" (second *command-line-args*) "number" i)
    (println (code (calls i)))
    (println (str "Clojure:\n" (in-clojure (calls i)) "Bloonk:\n" (get got i))))
  (println (count calls) "calls of pprint," (count wrong) "are different")
  (shutdown-agents)
  (System/exit (if (empty? wrong) 0 1)))
