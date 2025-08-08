(ns rinha-clj.gateway.repository
  (:require [rinha-clj.database :as db]
            [cheshire.core :as json]))
(defrecord Repository [])
(defn new-repository
  []
  (->Repository))
(defn insert-default
  [_ request-json]
  (try
    (db/save-direct request-json)
    (catch Exception _
      nil)))
(defn purge-payments
  [_]
  (try
    (db/purge)
    (catch Exception _
      nil)))
(defn get-summary
  [_ query]
  (try
    (db/summary query)
    (catch Exception _
      (json/generate-string {}))))