# Rinha de Backend 2025 — Clojure

Implementação em Clojure do desafio Rinha de Backend 2025, composta por:

- Gateway HTTP (Ring + Jetty + Compojure) com fila assíncrona e workers
- Serviço de “banco” em memória (agregação e sumarização)
- Nginx para balancear entre duas instâncias do gateway

A captura de pagamentos é encaminhada para um processador externo via HTTP (`payment-processor-default:8080`). A persistência/agg é mantida em memória (queues) dentro do processo.


## Sumário
- [Arquitetura](#arquitetura)
- [Requisitos](#requisitos)
- [Variáveis de ambiente](#variáveis-de-ambiente)
- [Como rodar (Docker Compose)](#como-rodar-docker-compose)
- [Como rodar localmente (Clojure CLI)](#como-rodar-localmente-clojure-cli)
- [Endpoints](#endpoints)
- [Exemplos de uso](#exemplos-de-uso)
- [Estrutura do projeto](#estrutura-do-projeto)
- [Notas e troubleshooting](#notas-e-troubleshooting)


## Arquitetura

- `gateway` (2 instâncias):
  - Exposição HTTP nas portas 8080 (interno), mapeadas para 9997 e 9998
  - Fila em memória (`ConcurrentLinkedQueue`) e workers (master + slaves) controlados por `TRIGGER` e `SLAVES`
  - Enriquecimento do payload com `requestedAt` (ISO-8601)
  - Encaminha POST para o processador de pagamentos externo: `http://payment-processor-default:8080/payments`
  - Gravação síncrona no “banco” em memória via chamadas de função (mesmo código, processo do gateway)

- `database`:
  - Serviço HTTP (Jetty) na porta 9090 com endpoints internos (`/save`, `/purge`, `/summary`)
  - Também utiliza filas em memória para agregar e sumarizar
  - Não é consumido via HTTP pelo gateway nesta versão (o gateway usa o namespace em memória diretamente)

- `nginx`:
  - Escuta em 9999 e balanceia para `gateway1:8080` e `gateway2:8080`


## Requisitos

- Docker e Docker Compose
- (Opcional para execução local) Clojure CLI (clojure / deps.edn)


## Variáveis de ambiente

- `TRIGGER` (ms): Limiar de tempo de resposta do processador para acordar slaves (default do código: `200`)
- `SLAVES`: Número de workers auxiliares (default do código: `2`)
- `ANALYST`: Habilita log periódico do tamanho da fila (default do código: `false`)
- `SOCKET`: Caminho de socket (não utilizado na versão atual)

Arquivo de exemplo em `config/.env`:
```
TRIGGER=10
SLAVES=0
ANALYST=false
```

Obs.: O `docker-compose.yml` define valores padrão via `${VAR:-valor}` para alguns serviços.


## Como rodar (Docker Compose)

1) Crie a rede externa exigida pelo compose para o processador de pagamentos:

```bash
docker network create payment-processor || true
```

2) Garanta que exista um serviço acessível como `payment-processor-default:8080` nessa rede. Você pode usar qualquer mock que responda `200` a `POST /payments`.

3) Suba os serviços:

```bash
docker compose up -d --build
```

Portas expostas:
- Nginx (balanceador): http://localhost:9999
- Gateways (direto): http://localhost:9997 e http://localhost:9998

Para logs:
```bash
docker compose logs -f --tail=100
```

Para derrubar:
```bash
docker compose down -v
```


## Como rodar localmente (Clojure CLI)

Requer Clojure CLI instalado. Em dois terminais:

- Terminal 1 ("database" em memória com HTTP 9090):
```bash
make database
```

- Terminal 2 (gateway HTTP 8080):
```bash
make gateway
```

Opcional: o target `make clean` remove `target/`.


## Endpoints

Base (via Nginx): `http://localhost:9999`

- GET `/health`
  - 200 OK, `{ "status": "healthy" }`

- POST `/payments`
  - Body: JSON com dados do pagamento (o serviço adiciona `requestedAt` automaticamente). Ex.: `{ "amount": 123.45 }`
  - 202 Accepted, sem corpo
  - Enfileira e tenta capturar no processador externo

- POST `/purge-payments`
  - Limpa as filas em memória
  - 200 OK, sem corpo

- GET `/payments-summary?from=ISO-8601&to=ISO-8601`
  - Retorna agregados por fila `default` e `fallback`
  - Exemplo de resposta:
    ```json
    {
      "default": {"totalRequests": 10, "totalAmount": 1234.56},
      "fallback": {"totalRequests": 0,  "totalAmount": 0.0}
    }
    ```
  - `from`/`to` opcionais; quando não informados, sumariza todos os itens

Notas:
- O serviço de `database` também expõe internamente `/save`, `/purge`, `/summary` (porta 9090), mas o gateway não consome esses endpoints nesta versão.


## Exemplos de uso

Via Nginx (recomendado):

```bash
# Health
curl -i http://localhost:9999/health

# Enfileirar pagamento
curl -i -X POST http://localhost:9999/payments \
  -H 'Content-Type: application/json' \
  -d '{"amount": 123.45}'

# Resumo completo
curl -s "http://localhost:9999/payments-summary" | jq .

# Resumo por janela de tempo
curl -s "http://localhost:9999/payments-summary?from=2025-01-01T00:00:00Z&to=2025-12-31T23:59:59Z" | jq .

# Limpar filas
curl -i -X POST http://localhost:9999/purge-payments
```


## Estrutura do projeto

```
.
├── deps.edn                 # Dependências e alias :fast (otimizações JVM)
├── docker-compose.yml       # database, gateway1, gateway2 e nginx
├── Dockerfile               # Build de imagem base (AOT de namespaces)
├── Makefile                 # Alvos: database, gateway, clean
├── config/
│   ├── nginx.conf           # Balanceamento para os gateways
│   └── .env                 # Variáveis de ambiente (exemplo)
└── src/rinha_clj/
    ├── database.clj         # Serviço de agregação/sumário em memória (porta 9090)
    └── gateway/
        ├── core.clj         # Boot do gateway (Jetty)
        ├── controller.clj   # Rotas HTTP
        ├── service.clj      # Fila, workers (master/slaves), enrich
        ├── repository.clj   # Integração com "database" (em memória)
        ├── client.clj       # HTTP client para o processador externo
        ├── middleware.clj   # Headers/performance
        └── vars.clj         # Leitura de envs (TRIGGER, SLAVES, ANALYST, SOCKET)
```


## Notas e troubleshooting

- Processador externo ausente: se `payment-processor-default:8080/payments` não responder 2xx, os itens podem ser re-enfileirados e a fila crescer. Forneça um mock que retorne 200 para testes.
- Recursos: o `docker-compose.yml` define limites de CPU/Mem por serviço (seu ambiente Docker precisa suportar).
- Alias `:fast`: ativa uma JVM enxuta (heap/Metaspace menores, TieredCompilation nível 1, direct-linking). Ajuste conforme necessidade.
- Nginx: expõe em `9999` e usa keep-alive. Você pode acessar os gateways diretamente em `9997` e `9998` para depuração.

---

Made with Clojure, Ring, Jetty e Compojure.
