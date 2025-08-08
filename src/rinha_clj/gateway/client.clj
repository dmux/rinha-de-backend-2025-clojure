(ns rinha-clj.gateway.client
  (:require [clj-http.client :as http]
            [clj-http.conn-mgr :as conn]))
(def ^:private connection-manager
  (conn/make-reusable-conn-manager
   {:timeout 3000
    :threads 4
    :default-per-route 2}))
(defrecord ProcessorClient [conn-mgr])
(defn new-client
  []
  (->ProcessorClient connection-manager))
(defn capture-default
  [client json-body]
  (let [url "http://payment-processor-default:8080/payments"
        conn-mgr (:conn-mgr client)]
    (try
      (let [resp (http/post url {:body json-body
                                 :headers {"Content-Type" "application/json"}
                                 :connection-manager conn-mgr
                                 :socket-timeout 3000
                                 :connection-timeout 1000
                                 :throw-exceptions false})]
        (<= 200 (:status resp) 299))
      (catch Exception _
        false))))