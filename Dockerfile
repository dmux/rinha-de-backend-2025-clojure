FROM clojure:latest

WORKDIR /app

COPY deps.edn .

RUN clojure -P

COPY src/ src/

RUN mkdir -p classes

RUN clojure -M -e "(binding [*compile-path* \"classes\"] (compile 'rinha-clj.database))" && \
    clojure -M -e "(binding [*compile-path* \"classes\"] (compile 'rinha-clj.gateway.core))"

EXPOSE 9090
