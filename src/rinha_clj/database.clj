(ns rinha-clj.database
  (:require [cheshire.core :as json])
  (:import [java.util.concurrent ConcurrentLinkedQueue]
           [java.time Instant]))

(defonce ^ConcurrentLinkedQueue default-queue (ConcurrentLinkedQueue.))
(defonce ^ConcurrentLinkedQueue fallback-queue (ConcurrentLinkedQueue.))

(defn- parse-json
  [body]
  (try
    (json/parse-string (slurp body) true)
    (catch Exception _ nil)))

(defn- round2
  [x]
  (/ (Math/round (* x 100.0)) 100.0))

(defn save
  [content]
  (let [req (parse-json content)]
    (when (and req (number? (:amount req)))
      (.add default-queue req))
    (json/generate-string "OK")))

(defn save-direct
  [json-string]
  (let [req (parse-json (java.io.StringReader. json-string))]
    (when (and req (number? (:amount req)))
      (.add default-queue req))))

(defn purge
  []
  (.clear default-queue)
  (.clear fallback-queue)
  (json/generate-string "OK"))

(defn summary
  [query]
  (let [{:keys [from to]} query
        from-inst (when from (try (Instant/parse from) (catch Exception _ nil)))
        to-inst   (when to   (try (Instant/parse to)   (catch Exception _ nil)))
        default-items (iterator-seq (.iterator default-queue))
        fallback-items (iterator-seq (.iterator fallback-queue))
        in-range? (fn [inst]
                    (and (or (nil? from-inst)
                             (not (.isBefore inst from-inst)))
                         (or (nil? to-inst)
                             (not (.isAfter inst to-inst)))))
        summarise (fn [items]
                    (if (and from-inst to-inst)
                      (reduce (fn [[cnt sum] item]
                                (let [ts (some-> (:requestedAt item) Instant/parse)]
                                  (if (and ts (in-range? ts))
                                    [(inc cnt) (+ sum (double (:amount item)))]
                                    [cnt sum])))
                              [0 0.0]
                              items)
                      [(count items) (reduce + 0.0 (map #(double (:amount %)) items))]))
        [d-count d-sum] (summarise default-items)
        [f-count f-sum] (summarise fallback-items)
        response {:default {:totalRequests d-count
                            :totalAmount (round2 d-sum)}
                  :fallback {:totalRequests f-count
                             :totalAmount (round2 f-sum)}}]
    (json/generate-string response)))

(defn -main
  [& _]
  (let [handler (fn [req]
                  (let [uri (:uri req)
                        method (:request-method req)
                        body (:body req)]
                    (cond
                      (and (= method :post) (= uri "/save"))
                      {:status 200 :headers {"Content-Type" "application/json"} :body (save body)}

                      (and (= method :post) (= uri "/purge"))
                      {:status 200 :headers {"Content-Type" "application/json"} :body (purge)}

                      (and (= method :post) (= uri "/summary"))
                      (let [query (parse-json body)]
                        {:status 200 :headers {"Content-Type" "application/json"}
                         :body (summary query)})

                      :else {:status 404 :body "Not Found"})))]
    (println "Starting database service on port 9090")
    (require 'ring.adapter.jetty)
    ((resolve 'ring.adapter.jetty/run-jetty) handler {:port 9090 :join? true})))