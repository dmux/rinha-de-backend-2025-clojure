CLJ = clojure
DB_MAIN = rinha-clj.database
GW_MAIN = rinha-clj.gateway.core

.PHONY: database gateway run build clean

database:
	$(CLJ) -M -m $(DB_MAIN)

gateway:
	$(CLJ) -M -m $(GW_MAIN)

run: database & \
	$(MAKE) gateway

build:
	$(CLJ) -M:uberjar build

clean:
	rm -rf target
