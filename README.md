# channel-sender

Multi-tenant notification delivery service. Clients send a notification over
a REST API, a worker delivers it (webhook for now) with retries, and the
client can check the delivery status.

**Stack:** Java 21, Spring Boot, Gradle (multi-module), Kafka, PostgreSQL,
MongoDB, Redis.

## How it works

```
client ──POST /notifications──▶ api-service ──▶ PostgreSQL (status PENDING)
                                     │
                                     ▼
                             Kafka: notifications
                                     │
                                     ▼
                              worker-service ──▶ webhook target
                                │        │
                                │        └──▶ MongoDB (every delivery attempt)
                                ▼
                     Kafka: notification-results ──▶ api-service ──▶ status SENT / FAILED
```

- **api-service**: tenants, API-key auth, accepts notifications, exposes status.
- **worker-service**: consumes notifications, delivers them, logs every attempt.
- **common**: shared event contracts and topic names.

**Redis** is used by the API for three things: cache of resolved API keys,
per-tenant rate limiting, and idempotency keys.

**Retries:** transient failures (network errors, 5xx, 408, 429) are retried
up to 5 times with exponential backoff (1s, 2s, 4s, 8s). Permanent 4xx errors
fail immediately. Exhausted messages go to the `notifications.DLT` topic.

## Status

### Done
- Multi-tenant model, API keys (stored as SHA-256 hashes), stateless auth filter
- `POST /notifications` (202 Accepted) and `GET /notifications/{id}`
- Kafka pipeline: API → worker → results back to API
- Webhook delivery with timeouts
- Delivery attempt log in MongoDB
- Redis: API key cache, per-tenant rate limit (429 + `Retry-After`), `Idempotency-Key`
- Retries with exponential backoff, dead letter topic, malformed message handling
- Flyway migrations

### Planned
- Integration tests (Testcontainers)
- CI (GitHub Actions)
- Email and Telegram channels
- Transactional outbox (see limitations)
- SSRF protection for webhook targets
- Metrics (Actuator + Prometheus)
- Dockerfiles and Kubernetes manifests

## Run locally

**Requirements:** JDK 21, Docker

### 1. Configure environment

Linux / macOS:
```bash
cp .env.example .env
```

Windows (PowerShell):
```powershell
Copy-Item .env.example .env
```

### 2. Start infrastructure

```bash
docker compose up -d
```

### 3. Run the services

In two terminals (use `.\gradlew` on Windows):

```bash
./gradlew :api-service:bootRun
./gradlew :worker-service:bootRun
```

Health check: http://localhost:8080/actuator/health

### 4. Try it

(On Windows PowerShell use `curl.exe` instead of `curl`.)

Create a tenant (the API key is returned once, save it):
```bash
curl -X POST http://localhost:8080/tenants \
  -H "Content-Type: application/json" \
  -d '{"name":"acme"}'
```

Send a notification (a temporary URL from https://webhook.site works well):
```bash
curl -X POST http://localhost:8080/notifications \
  -H "Content-Type: application/json" \
  -H "X-API-Key: <your key>" \
  -H "Idempotency-Key: order-123" \
  -d '{"channel":"WEBHOOK","target":"https://webhook.site/<id>","payload":"hello"}'
```

Check the status (`PENDING` → `SENT` or `FAILED`):
```bash
curl -H "X-API-Key: <your key>" http://localhost:8080/notifications/<id>
```

### Service ports

| Service    | Port  |
|------------|-------|
| API        | 8080  |
| PostgreSQL | 5432  |
| MongoDB    | 27017 |
| Redis      | 6379  |
| Kafka      | 29092 |

## Known limitations

- **No outbox:** the notification is saved to PostgreSQL and then published to
  Kafka as two separate steps. If Kafka is down in between, the notification
  stays `PENDING`.
- **Blocking retries:** backoff pauses the partition. Under heavy load,
  separate retry topics would be a better fit.
- **Revoked API keys** keep working until the cache entry expires (5 minutes).
- **Idempotency** matches on the key only, it does not compare request bodies.
- **Rate limit** is a fixed window, so bursts around a minute boundary are possible.
- `POST /tenants` is open to everyone (MVP).
- Webhook targets are not validated yet (SSRF).