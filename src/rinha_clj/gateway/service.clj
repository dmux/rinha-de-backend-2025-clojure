(ns rinha-clj.gateway.service
  (:require [rinha-clj.gateway.vars :as vars]
            [rinha-clj.gateway.client :as client]
            [rinha-clj.gateway.repository :as repo]
            [clojure.core.async :as async]
            [cheshire.core :as json])
  (:import [java.util.concurrent ConcurrentLinkedQueue]
           [java.time Instant]))
(defrecord Service [client repository queue notify])
(defn new-service
  [client repository]
  (->Service client
             repository
             (ConcurrentLinkedQueue.)
             (async/chan)))
(defn submit
  [service request-json]
  (.add (:queue service) request-json))
(defn- enrich-json
  [^String request]
  (try
    (let [parsed (json/parse-string request true)
          enriched (assoc parsed :requestedAt (.toString (Instant/now)))]
      (json/generate-string enriched))
    (catch Exception _
      (let [pos (.lastIndexOf request "}")]
        (if (neg? pos)
          request
          (let [prefix (.substring request 0 pos)
                now (.toString (Instant/now))]
            (str prefix ",\"requestedAt\":\"" now "\"}")))))))
(defn initialize-master-worker
  [service]
  (let [trigger (vars/trigger)
        queue (:queue service)
        client (:client service)
        repository (:repository service)
        notify (:notify service)]
    (future
      (loop []
        (if-let [request (.poll queue)]
          (let [json (enrich-json request)
                start (System/nanoTime)
                success (client/capture-default client json)
                duration (/ (double (- (System/nanoTime) start)) 1e6)]
            (if success
              (do
                (repo/insert-default repository json)
                (when (<= duration trigger)
                  (async/offer! notify :wake)))
              (.add queue request))
            (recur))
          (do
            (Thread/yield)
            (recur)))))))
(defn initialize-slave-workers
  [service]
  (let [workers (vars/slaves)
        trigger (vars/trigger)
        queue (:queue service)
        client (:client service)
        repository (:repository service)
        notify (:notify service)]
    (dotimes [_ workers]
      (future
        (loop []
          (when (async/<!! notify)
            (loop []
              (when-let [request (.poll queue)]
                (let [json (enrich-json request)
                      start (System/nanoTime)
                      success (client/capture-default client json)
                      duration (/ (double (- (System/nanoTime) start)) 1e6)]
                  (if success
                    (do
                      (repo/insert-default repository json)
                      (when (<= duration trigger)
                        (recur)))
                    (.add queue request))))))
          (recur))))))
(defn initialize-data-analyst
  [service]
  (when (vars/analyst)
    (let [queue (:queue service)]
      (future
        (loop []
          (Thread/sleep 2000)
          (let [len (.size queue)]
            (when (pos? len)
              (println "QUEUE_LEN:" len)))
          (recur))))))