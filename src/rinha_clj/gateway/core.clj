(ns rinha-clj.gateway.core
  (:require [ring.adapter.jetty :as jetty]
            [rinha-clj.gateway.client :as client]
            [rinha-clj.gateway.repository :as repository]
            [rinha-clj.gateway.service :as service]
            [rinha-clj.gateway.vars :as vars]
            [rinha-clj.gateway.controller :as controller])
  (:import [java.io File]
           [java.nio.file Files]))
(defn- log-vars
  []
  (println "VERSION: 1.0 CLOJURE-OPTIMIZED")
  (println "TRIGGER:" (vars/trigger))
  (println "SLAVES:" (vars/slaves)))
(defn- clean-socket!
  [path]
  (when path
    (let [f (File. path)]
      (when (.exists f)
        (try
          (Files/delete (.toPath f))
          (catch Exception _ nil)))))
  nil)
(defn -main
  [& _]
  (let [processor (client/new-client)
        repo (repository/new-repository)
        svc (service/new-service processor repo)]
    (service/initialize-master-worker svc)
    (service/initialize-slave-workers svc)
    (service/initialize-data-analyst svc)
    (log-vars)
    (clean-socket! (vars/socket))
    (let [handler (controller/routes svc repo)
          jetty-options {:port 8080 
                         :join? true
                         :max-threads 8
                         :min-threads 2
                         :max-idle-time 10000
                         :send-server-version? false
                         :send-date-header? false}]
      (println "Starting gateway service on port 8080")
      (jetty/run-jetty handler jetty-options))))