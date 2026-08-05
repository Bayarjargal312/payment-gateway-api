# payment-gateway-api

A production-grade payment processing REST API demonstrating idempotency, transaction state machines, and reliability patterns for fintech backends.

[![CI](https://github.com/Bayarjargal312/payment-gateway-api/actions/workflows/ci.yml/badge.svg)](https://github.com/Bayarjargal312/payment-gateway-api/actions/workflows/ci.yml)
![Java 21](https://img.shields.io/badge/Java-21-orange)
![Spring Boot 3.3](https://img.shields.io/badge/Spring%20Boot-3.3-green)
![License: MIT](https://img.shields.io/badge/License-MIT-blue)

## Features

- **Payment intent lifecycle** — `CREATED → AUTHORIZED → CAPTURED / FAILED / REFUNDED`, enforced by an explicit state machine in the domain layer. Illegal transitions return `409 Conflict` with an RFC-7807 body listing the allowed transitions.
- **Idempotent creation** — clients send an `Idempotency-Key` header on `POST /api/v1/payments`. Duplicate requests return the original response; reusing a key with a different payload returns `422`.
- **Optimistic locking** — `@Version` on the payment entity turns concurrent state changes into a deterministic `409` instead of lost updates.
- **Reliable webhooks** — state changes write an outbox row in the same transaction; a scheduled job delivers with exponential backoff (configurable max attempts) and dead-letters permanent failures. Payloads are HMAC-SHA256 signed when the merchant configures a secret.
- **Exact money handling** — amounts are `long` minor units plus an ISO-4217 currency code. No floating point, ever.
- **RFC-7807 errors** — every error is `application/problem+json` with a stable `type` URI.
- **OpenAPI** — interactive docs at `/swagger-ui.html` via springdoc.

## Architecture

Layered, dependency-inward:

```
api/            controllers, DTOs, problem-details mapping
domain/         entities, state machine, services, domain exceptions
infrastructure/ JPA repositories, Redis idempotency store, webhook client + scheduler
```

### Request flow

```mermaid
sequenceDiagram
    participant C as Client
    participant API as PaymentController
    participant R as Redis
    participant S as PaymentService
    participant DB as PostgreSQL
    participant J as Webhook Scheduler
    participant M as Merchant Endpoint

    C->>API: POST /api/v1/payments (Idempotency-Key)
    API->>R: lookup key
    alt key seen, same payload
        R-->>API: recorded response
        API-->>C: original response (replayed)
    else new key
        API->>S: create payment
        S->>DB: INSERT payment (tx)
        API->>R: record response (SET NX + TTL)
        API-->>C: 201 Created
    end
    C->>API: POST /payments/{id}/capture
    API->>S: capture
    S->>DB: UPDATE status + INSERT webhook outbox row (same tx)
    J->>DB: poll due deliveries
    J->>M: POST signed payload
    alt 2xx
        J->>DB: mark DELIVERED
    else failure
        J->>DB: reschedule with exponential backoff, or DEAD_LETTER
    end
```

### Payment state machine

```mermaid
stateDiagram-v2
    [*] --> CREATED
    CREATED --> AUTHORIZED: authorize
    CREATED --> FAILED: issuer decline
    AUTHORIZED --> CAPTURED: capture
    AUTHORIZED --> FAILED: capture failure
    CAPTURED --> REFUNDED: refund
    FAILED --> [*]
    REFUNDED --> [*]
```

## API reference

| Method | Path | Description | Notable responses |
|--------|------|-------------|-------------------|
| `POST` | `/api/v1/payments` | Create a payment intent (requires `Idempotency-Key` header) | `201`, `400`, `422` key reuse |
| `GET` | `/api/v1/payments/{id}` | Get a payment | `200`, `404` |
| `GET` | `/api/v1/payments?merchantId=&page=&size=` | List payments, newest first | `200` |
| `POST` | `/api/v1/payments/{id}/authorize` | Authorize (or fail, if the stub issuer declines) | `200`, `404`, `409` |
| `POST` | `/api/v1/payments/{id}/capture` | Capture an authorized payment | `200`, `404`, `409` |
| `POST` | `/api/v1/payments/{id}/refund` | Full refund of a captured payment | `200`, `404`, `409` |
| `PUT` | `/api/v1/merchants/{merchantId}/webhook-config` | Create/replace webhook destination (+ optional signing secret) | `200`, `400` |
| `GET` | `/api/v1/merchants/{merchantId}/webhook-config` | Get webhook configuration (secret never echoed) | `200`, `404` |

Demo note: the stubbed issuer declines any amount whose minor units end in `99` (e.g. `1099`), driving the payment to `FAILED` — handy for exercising the failure path.

### Example

```bash
curl -X POST http://localhost:8080/api/v1/payments \
  -H "Content-Type: application/json" \
  -H "Idempotency-Key: 3f1c2a9e-order-42" \
  -d '{"merchantId":"acme","amountMinor":2500,"currency":"USD","description":"order-42"}'
```

## Running it

```bash
docker compose up --build
```

The API is at `http://localhost:8080`, Swagger UI at `http://localhost:8080/swagger-ui.html`. No secrets are baked in; everything is overridable via environment variables (`DB_URL`, `DB_USERNAME`, `DB_PASSWORD`, `REDIS_HOST`, `REDIS_PORT`, `WEBHOOK_MAX_ATTEMPTS`, …).

## Running the tests

```bash
# Unit + web-slice tests
mvn test

# Everything, including Testcontainers integration tests
# (requires a running Docker daemon)
mvn verify
```

Integration tests (`*IT`, tagged `integration`) spin up real PostgreSQL and Redis containers and exercise the full lifecycle end-to-end. CI runs them on every push.

## Design decisions

**Why idempotency keys in Redis?** Idempotency records are hot-path (checked on every `POST`), short-lived, and derivable — perfect Redis material. TTL gives free expiry with no cleanup job, and `SET NX` prevents a racing duplicate from overwriting the first recorded response. Losing Redis only narrows the duplicate-suppression window; it can never corrupt payment state, which stays in PostgreSQL.

**Why optimistic locking?** Payment state changes are short transactions with low contention. Pessimistic locks would serialize all access and invite lock-wait pileups; a `@Version` column lets the common case run lock-free and turns the rare conflicting write into an explicit `409` the client can retry — which is exactly the semantics a payments API should expose.

**Why an outbox-style webhook table?** Firing HTTP calls inside the payment transaction couples your commit latency to a merchant's server, and firing them after commit means a crash loses the notification. Writing the delivery record in the same transaction as the state change makes "state changed" and "notification queued" atomic. A scheduled drainer then retries with exponential backoff and dead-letters what never succeeds — deliveries are at-least-once, which is why every payload carries a unique `eventId` for receiver-side deduplication.

**Why minor units instead of BigDecimal?** A `long` of minor units plus a currency code makes rounding errors unrepresentable at the storage boundary and matches how card networks and most PSP APIs model money.

## About

Portfolio project by **Bayarjargal Nurdevgachil** — a backend developer specializing in fintech and payment systems. Built to demonstrate the reliability patterns that real payment infrastructure depends on: idempotency, explicit state, transactional outboxes, and honest error contracts. MIT licensed.
