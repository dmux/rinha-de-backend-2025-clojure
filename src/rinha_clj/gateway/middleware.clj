(ns rinha-clj.gateway.middleware)
#_{:clojure-lsp/ignore [:clojure-lsp/unused-public-var]}
(defn wrap-performance
  [handler]
  (fn [request]
    (let [response (handler request)]
      (-> response
          (update :headers assoc 
                  "Connection" "keep-alive"
                  "Server" "rinha-clj")))))
#_{:clojure-lsp/ignore [:clojure-lsp/unused-public-var]}
(defn wrap-skip-body-parsing
  [handler skip-paths]
  (fn [request]
    (if (contains? skip-paths (:uri request))
      (handler (dissoc request :body))
      (handler request))))
