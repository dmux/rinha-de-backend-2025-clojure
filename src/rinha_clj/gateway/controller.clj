(ns rinha-clj.gateway.controller
  (:require [compojure.core :refer [POST GET]]
            [compojure.route :as route]
            [ring.util.response :as response]
            [rinha-clj.gateway.service :as service]
            [rinha-clj.gateway.repository :as repository])
  )
(defn health-handler []
  {:status 200
   :headers {"Content-Type" "application/json"
             "Connection" "keep-alive"}
   :body "{\"status\":\"healthy\"}"})
;; Removed duplicate definition of routes
(defn routes
  [service repository]
  (compojure.core/routes
    (GET "/health" [] (health-handler))
    (POST "/payments" req
          (let [body (slurp (:body req))]
            (service/submit service body)
            {:status 202
             :headers {"Connection" "keep-alive"}
             :body nil}))
    (POST "/purge-payments" []
          (repository/purge-payments repository)
          (response/response nil))
    (GET "/payments-summary" req
         (let [params (:query-params req)
               summary-json (repository/get-summary repository params)]
           (-> (response/response summary-json)
               (response/header "Content-Type" "application/json")
               (response/status 200))))
    (route/not-found "Not Found")))