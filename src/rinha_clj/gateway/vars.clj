(ns rinha-clj.gateway.vars)
(defn trigger
  []
  (try
    (Long/parseLong (System/getenv "TRIGGER"))
    (catch Exception _ 200)))
(defn slaves
  []
  (try
    (Integer/parseInt (System/getenv "SLAVES"))
    (catch Exception _ 2)))
(defn analyst
  []
  (try
    (Boolean/parseBoolean (System/getenv "ANALYST"))
    (catch Exception _ false)))
(defn socket
  []
  (System/getenv "SOCKET"))