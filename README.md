<div align="center">

# 💸 Monetra

**A fault-tolerant payment backend with an offline wallet and a tamper-evident ledger**

![Java](https://img.shields.io/badge/Java-21-orange)
![Spring Boot](https://img.shields.io/badge/Spring%20Boot-3.3.4-6DB33F)
![PostgreSQL](https://img.shields.io/badge/PostgreSQL-16-336791)
![Kafka](https://img.shields.io/badge/Kafka-3.7-231F20)
![Redis](https://img.shields.io/badge/Redis-7-DC382D)
![Docker](https://img.shields.io/badge/Docker-Compose-2496ED)
![License](https://img.shields.io/badge/License-Apache%202.0-blue)

</div>

Monetra moves money between wallets **correctly, exactly once, and provably**, even with retries, crashes, duplicate messages, or no internet.

> Maven modules and Java packages use the internal codename **PayFlow** (`payflow-api`, `com.payflow.*`).

---

## Why it's interesting

| Problem | Solution |
| :-- | :-- |
| Concurrent transfers overdraw a wallet | Row locks (`SELECT … FOR UPDATE`) in **deterministic UUID order**: no deadlocks, no negative balances |
| Client retries cause double charges | **Idempotency keys** with SHA-256 payload hashing |
| DB commits but Kafka event is lost | **Transactional Outbox** with `SKIP LOCKED` polling |
| Kafka delivers an event twice | **Atomic consumer dedup** (`processed_events` lease) |
| Someone edits ledger history | **Immutability triggers** + **Merkle-tree proofs** (RFC 6962) |
| Payments with no signal | **Offline wallet**: ECDSA-signed receipts, settled later |
| Offline double-spend | **Fraud proofs**, auto device revocation, reserve-backed receivers |
| Books drift out of balance | **Reconciliation engine** audits ledger parity |

---

## Architecture

```text
 Clients (REST / Android SDK)
        │ HTTPS + JWT
        ▼
 ┌────────────────┐  outbox   ┌───────┐  consume  ┌──────────────────┐
 │  payflow-api   │──────────▶│ Kafka │──────────▶│  payflow-worker  │
 │  :8080         │           └───────┘           │  :8081           │
 └───┬────────┬───┘                               │  dedup·retry·DLQ │
     │        │                                   │  fraud alerts    │
     ▼        ▼                                   └────────┬─────────┘
 PostgreSQL  Redis (balance cache)                         │
     ▲                                                     │
     └─────────────────────────────────────────────────────┘
 Prometheus ◀── /actuator/prometheus ── api + worker ──▶ Grafana
```

**Style:** modular monolith + async worker. Debit, credit, ledger entries and the outbox event commit in **one PostgreSQL transaction**, so the critical path needs no 2PC or sagas.

| Module | Purpose |
| :-- | :-- |
| `payflow-core` | Entities, repositories, events, exceptions, Merkle tree, JSON logging |
| `payflow-api` | REST API: auth, wallets, payments, offline settlement, ledger proofs, reconciliation |
| `payflow-worker` | Kafka consumers, retry/DLQ, alert routing (in-app / log / webhook) |
| `payflow-client-android` | Protocol/crypto SDK for the offline wallet (no UI) |

---

## Core features

**Payments**
- Atomic wallet-to-wallet transfers with a double-entry ledger (`NUMERIC(19,4)`)
- Currency checks, Redis cache-aside balance reads (evicted **after commit**)

**Reliability**
- Outbox publisher → Kafka (`payment-events`, `payment-retry`, `payment-dlq`, `fraud-alerts`)
- Manual acks, bounded retries, DLQ with critical alert
- Graceful shutdown, idempotency lease recovery after a crash

**Offline wallet**
1. **Online:** reserve an allowance, receive a signed certificate (ECDSA P-256)
2. **Offline:** sender signs a receipt in the device keystore, delivered over NFC/BLE
3. **Online:** receiver submits receipts, backend settles from reserved funds

A double-spend is detected when one device signs two receipts for the same counter. A fraud proof is stored **only if both signatures verify** (no framing). The device is then revoked, the reserve frozen, and honest receivers are paid from it. Offline limits scale with a reputation tier (`NEW` → `GOLD`).

**Tamper-evident ledger**
- Batched Merkle roots (RFC 6962), hash-chained, exposed via public endpoints
- Clients can verify their own entry's inclusion without trusting the server

**Reconciliation**
- `Σ debits = Σ credits`, no negative balances, every payment has matching entries, Merkle roots recompute correctly

---

## Quick start

**Prerequisites:** Java 21, Maven 3.9+, Docker

```bash
git clone https://github.com/tanusingh04/Monetra.git
cd Monetra
cp docker/.env.example docker/.env      # set APP_JWT_SECRET to a strong value
docker compose up --build -d
docker compose ps                       # wait until healthy
```

| URL | What |
| :-- | :-- |
| http://localhost:8080/swagger-ui.html | API docs |
| http://localhost:8080/actuator/health | Health (Postgres, Redis, Kafka) |
| http://localhost:9090 | Prometheus |
| http://localhost:3000 | Grafana |

**Local development**
```bash
docker compose up -d postgres redis kafka
mvn spring-boot:run -pl payflow-api
mvn spring-boot:run -pl payflow-worker      # separate terminal
```

> ⚠️ Always override `APP_JWT_SECRET` outside local development.

---

## Try it

```bash
# Register
curl -X POST localhost:8080/api/auth/register -H "Content-Type: application/json" \
  -d '{"username":"alice","email":"alice@example.com","password":"Password123!","initialDeposit":10000}'

# Transfer (safe to retry with the same key)
curl -X POST localhost:8080/api/payments/transfer \
  -H "Authorization: Bearer <JWT>" -H "Idempotency-Key: pay-001" \
  -H "Content-Type: application/json" \
  -d '{"senderWalletId":"<A>","receiverWalletId":"<B>","amount":3000,"currency":"INR"}'
```

---

## API overview

| Area | Endpoints |
| :-- | :-- |
| Auth | `POST /api/auth/register`, `POST /api/auth/login` |
| Wallets | `GET /api/wallets/me`, `/me/balance`, `/me/transactions` |
| Payments | `POST /api/payments/transfer`, `GET /api/payments/{id}`, `/history` |
| Offline | `POST /api/offline/devices/enroll` · `/revoke`, `POST /api/offline/allowance/allocate`, `POST /api/offline/sync/settle` |
| Ledger proofs | `GET /api/ledger/entries/{id}/proof`, `GET /api/public/ledger/roots` |
| Notifications | `GET /api/notifications`, `POST /api/notifications/{id}/read` |
| Admin | `/api/admin/reconciliation/*`, `/api/admin/offline/fraud-proofs/*`, `/api/admin/ledger/*`, `/api/admin/alerts` |

Full list with schemas: Swagger UI.

---

## Testing

```bash
mvn clean verify
mvn test -Dtest=ConcurrentTransferIntegrationTest   # parallel ₹800 withdrawals from a ₹1,000 wallet
```

Covers concurrency, idempotency, outbox, offline settlement and fraud proofs, Merkle proofs, and worker consumers.

---

## Security

- Stateless JWT (JJWT), BCrypt (strength 12), role-based access (`USER` / `ADMIN`)
- ECDSA P-256 / SHA-256 only; no custom crypto
- Secrets redacted from logs; HMAC-signed webhooks
- Secrets injected via env vars or AWS Secrets Manager

## Observability

Micrometer → Prometheus → Grafana, structured JSON logs with `X-Correlation-ID` propagated through Kafka, and a custom health check for Postgres, Redis and Kafka.

## Deployment

Docker Compose for local use. Terraform for AWS (VPC, ALB, ECS Fargate, RDS, ElastiCache, Secrets Manager, CloudWatch). GitHub Actions for CI and deploy.

---

## Trade-offs and limitations

- Pessimistic locking means a very hot wallet serializes its transfers (chosen for correctness).
- Outbox polling (2 s) instead of CDC: simpler, but adds up to about 2 s of event latency.
- Offline double-spend can't be *prevented* on a rooted device; it is detectable, attributable and bounded in loss.
- Single-currency transfers only; internal ledger only (no UPI/ACH integration).
- Merkle roots are anchored to logs only; external anchoring is a future extension.

## Docs

[Offline wallet design](docs/OFFLINE_WALLET_DESIGN.md) · [Ledger proofs](docs/LEDGER_PROOFS.md) · [Observability](docs/OBSERVABILITY.md) · [AWS deployment](docs/AWS_DEPLOYMENT_GUIDE.md) · [Production audit](docs/PRODUCTION_AUDIT.md)

## License

Apache 2.0 · **Tanu Singh** ([@tanusingh04](https://github.com/tanusingh04))
