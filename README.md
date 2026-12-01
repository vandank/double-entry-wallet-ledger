# Mini Digital Wallet & Ledger

[![CI](https://github.com/vandank/double-entry-wallet-ledger/actions/workflows/ci.yml/badge.svg)](https://github.com/vandank/double-entry-wallet-ledger/actions/workflows/ci.yml)
![Java 21](https://img.shields.io/badge/Java-21-orange)
![Spring Boot 4.1](https://img.shields.io/badge/Spring%20Boot-4.1-6DB33F)
![PostgreSQL 16](https://img.shields.io/badge/PostgreSQL-16-336791)

A wallet service built on a **double-entry, append-only ledger**: users can deposit, withdraw and
transfer money (INR), and every money movement balances to the cent, even under heavy concurrency
and client retries.

**Stack:** Java 21 · Spring Boot 4.1 (Spring Framework 7, Spring Security 7, Hibernate 7) · PostgreSQL 16 ·
Flyway · Caffeine · springdoc-openapi · JUnit 5 / Mockito / Testcontainers · Docker · GitHub Actions

---

## Highlights

| Concern | How it is handled |
|---|---|
| **Correct money** | Double-entry bookkeeping: each transaction writes a DEBIT and a CREDIT of equal amount. `BigDecimal` / `NUMERIC(19,4)`, never floating point. |
| **Auditability** | Ledger rows are append-only: `@Immutable` entities **and** PostgreSQL triggers reject `UPDATE`/`DELETE`. Corrections are new reversing transactions. |
| **Concurrency** | Pessimistic row locks (`SELECT … FOR NO KEY UPDATE`) taken in one global order (user wallets by id, then the SYSTEM wallet), so opposite transfers can't deadlock. `@Version` optimistic locking as a safety net. |
| **Safe retries** | Every money-moving request needs an `Idempotency-Key`. A repeat returns the original result. A reused key with a different payload is rejected (SHA-256 request fingerprint). A concurrent duplicate that loses the unique-constraint race is recovered in a fresh transaction. |
| **Self-checking** | `GET /api/admin/reconciliation` verifies debits = credits, all balances sum to zero, every transaction balances and every cached balance matches the ledger, from one `REPEATABLE READ` snapshot. |
| **Security** | Stateless JWT (HS256) via Spring Security's OAuth2 resource server, BCrypt passwords, USER/ADMIN roles, per-wallet ownership checks (others' wallets return 404 to prevent enumeration). |
| **Errors** | Every error, including 401/403 from the security filters, is an RFC 9457 `application/problem+json` response. |
| **Performance** | Caffeine caches for immutable/read-heavy data only (wallet ownership, profiles). Balances are deliberately never cached. |
| **Quality** | 37 tests: unit, web-slice, Testcontainers integration, multi-threaded concurrency and invariant tests (~87% line coverage), run in CI. |

---

## Architecture

```mermaid
flowchart LR
    client([Client / Postman / Swagger UI])
    subgraph app[Spring Boot application]
        direction LR
        sec[Security filter chain<br/>JWT validation, roles]
        ctl[Controllers<br/>HTTP + validation only]
        svc[Services<br/>business rules, ownership,<br/>idempotency, @Transactional]
        cache[(Caffeine caches)]
        repo[Spring Data JPA<br/>repositories]
        adv[GlobalExceptionHandler<br/>ProblemDetail]
    end
    db[(PostgreSQL 16<br/>Flyway-managed schema<br/>append-only triggers)]

    client -- "Bearer JWT" --> sec --> ctl --> svc --> repo --> db
    svc <--> cache
    ctl -. errors .-> adv
```

**Layering:** controllers are thin (HTTP mapping and validation). Services own the transaction
boundaries and business rules. Repositories are Spring Data interfaces. DTOs are Java records, and
entities never leave the service layer.

### How a transfer works

```mermaid
sequenceDiagram
    autonumber
    participant C as Client
    participant LS as LedgerService<br/>(not transactional)
    participant LP as LedgerPostingService<br/>(@Transactional)
    participant DB as PostgreSQL

    C->>LS: POST /api/transfers + Idempotency-Key
    LS->>LS: caller owns source wallet? (cached lookup, before any lock)
    LS->>LP: transfer(from, to, amount, key, fingerprint)
    LP->>DB: SELECT transaction WHERE idempotency_key = key
    alt key already used
        DB-->>LP: existing row
        LP-->>C: original result (or 422 if payload differs)
    else new key
        LP->>DB: lock both wallets FOR NO KEY UPDATE (sorted by id)
        LP->>LP: debit sender (insufficient funds = 422, rollback)<br/>credit receiver
        LP->>DB: INSERT transaction (unique key) + DEBIT entry + CREDIT entry<br/>UPDATE both cached balances
        DB-->>LP: COMMIT
        LP-->>C: 201 Created
    end
    Note over LS,DB: If a concurrent duplicate wins the race, the INSERT hits the unique constraint.<br/>LedgerService re-reads the winner in a NEW transaction and returns its result.
```

### Data model

```mermaid
erDiagram
    USERS ||--o| WALLETS : owns
    USERS ||--o{ TRANSACTIONS : initiates
    TRANSACTIONS ||--|{ LEDGER_ENTRIES : "has 2 legs"
    WALLETS ||--o{ LEDGER_ENTRIES : "posted to"

    USERS {
        uuid id PK
        varchar email UK
        varchar password_hash "BCrypt"
        varchar full_name
        varchar role "USER | ADMIN"
    }
    WALLETS {
        uuid id PK
        uuid user_id FK "NULL only for SYSTEM"
        varchar type "USER | SYSTEM"
        varchar currency "INR"
        numeric balance "cached; CHECK >= 0 for USER"
        bigint version "optimistic lock"
    }
    TRANSACTIONS {
        uuid id PK
        varchar type "DEPOSIT | WITHDRAWAL | TRANSFER"
        varchar idempotency_key UK
        varchar request_hash "SHA-256 of payload"
        uuid initiated_by FK
    }
    LEDGER_ENTRIES {
        uuid id PK
        uuid transaction_id FK
        uuid wallet_id FK
        varchar direction "DEBIT | CREDIT"
        numeric amount "CHECK > 0"
        numeric balance_after
    }
```

The **SYSTEM wallet** (`00000000-0000-0000-0000-000000000001`) represents the outside world and may go negative:

| Operation | DEBIT | CREDIT |
|---|---|---|
| Deposit | SYSTEM | user |
| Withdrawal | user | SYSTEM |
| Transfer | sender | receiver |

So the sum of **all** wallet balances is always exactly zero, which is what the reconciliation check verifies.

---

## API

Interactive docs: **http://localhost:8080/swagger-ui.html** (click *Authorize* and paste a token).

| Method | Path | Auth | Description |
|---|---|---|---|
| POST | `/api/auth/signup` | public | Create a user and an empty INR wallet |
| POST | `/api/auth/login` | public | Email + password → JWT access token |
| GET | `/api/me` | user | Profile and wallet id |
| GET | `/api/wallets/{id}` | owner / admin | Wallet balance |
| POST | `/api/wallets/{id}/deposits` | owner | Deposit (`Idempotency-Key` header) |
| POST | `/api/wallets/{id}/withdrawals` | owner | Withdraw (`Idempotency-Key` header) |
| POST | `/api/transfers` | owner of source | Transfer to another user (`Idempotency-Key` header) |
| GET | `/api/wallets/{id}/entries?page&size` | owner / admin | Paged statement, newest first |
| GET | `/api/admin/reconciliation` | admin | Ledger integrity report |
| GET | `/api/admin/wallets?page&size` | admin | All wallets, including SYSTEM |
| GET | `/api/admin/wallets/{id}/entries` | admin | Any wallet's statement |
| GET | `/actuator/health` | public (details: admin) | Health, DB status |

Example:

```bash
curl -X POST http://localhost:8080/api/transfers \
  -H "Authorization: Bearer $TOKEN" \
  -H "Idempotency-Key: 7f9c1e2a-transfer-001" \
  -H "Content-Type: application/json" \
  -d '{"fromWalletId":"<yours>","toWalletId":"<theirs>","amount":120.50}'
```

| Status | Meaning |
|---|---|
| 201 | Created (or the original result of a replayed idempotency key) |
| 400 | Validation failed: `errors` lists each bad field (e.g. more than 2 decimals) |
| 401 / 403 | Missing or invalid token / wrong role |
| 404 | Wallet does not exist **or is not yours** |
| 409 | Concurrent modification or conflicting data: safe to retry |
| 422 | Insufficient funds, same-wallet transfer, or idempotency key reused with a different payload |

A ready-made **Postman collection** is in [`postman/`](postman/MiniWallet.postman_collection.json).
Its scripts store tokens and ids automatically, so you can run it top to bottom.

---

## Running it

Prerequisites: JDK 21 and Docker. Maven is not needed (use the wrapper).

**Option A: everything in Docker**

```bash
cp .env.example .env            # then edit the secrets
docker compose up -d --build    # Postgres + app on http://localhost:8080
```

**Option B: database in Docker, app on your machine** (profile `local`)

```bash
docker compose up -d postgres   # Postgres on localhost:5433
cd wallet-service
./mvnw spring-boot:run          # Windows: .\mvnw.cmd spring-boot:run
```

The `local` profile creates a development admin `admin@wallet.local` / `admin-dev-password`.
In Docker, the admin comes from `APP_ADMIN_EMAIL` / `APP_ADMIN_PASSWORD`.

| Profile | Used for | Configuration source |
|---|---|---|
| `local` (default) | Laptop development | `application-local.yml` (dev-only values) |
| `docker` | Container | Environment variables only (`.env` / compose) |
| `test` | Automated tests | `application-test.yml` + Testcontainers |

---

## Testing

```bash
cd wallet-service
./mvnw verify      # needs Docker running (Testcontainers)
```

| Layer | Examples |
|---|---|
| Unit (JUnit 5, Mockito) | Wallet money rules, request fingerprints, idempotency race recovery |
| Web slice (`@WebMvcTest`) | Status codes, validation errors, 401/403/404/422 mapping with the real security config |
| Integration (Testcontainers PostgreSQL 16) | Full HTTP flows, replay, ownership, overdraft, admin reconciliation |
| Concurrency | 200 simultaneous opposite transfers, deposits and withdrawals: no deadlocks, exact balances. 20 identical requests: one transaction. 30 racing withdrawals: no overdraft. |
| Invariants | Debits = credits, balances sum to 0, append-only triggers, drift detection, DB `CHECK` constraints |

Coverage report: `wallet-service/target/site/jacoco/index.html`. CI runs the same build on every push
(`.github/workflows/ci.yml`) and checks that the Docker image builds.

---

## Design decisions & trade-offs

- **Cached balance + ledger.** Reading a balance is a single-row lookup. The ledger stays the source of
  truth, and reconciliation proves the two agree.
- **Pessimistic over optimistic locking for money movement.** Under contention, optimistic locking
  turns into retry storms. Row locks queue requests instead. `@Version` is kept to catch any code path
  that forgets to lock.
- **The hot SYSTEM row.** Every deposit and withdrawal touches it, so it serialises those operations. It is
  locked *last* to keep the hold short. At larger scale, options include sharding it into N sub-accounts,
  not maintaining a cached SYSTEM balance (derive it from the ledger), or batching external settlements.
- **404 instead of 403** for other users' wallets: the API never confirms that a wallet id exists.
- **HS256 with a shared secret** fits a single service. With several services, switch to RS256 and a
  JWKS endpoint so verifiers don't hold the signing key.
- **Caffeine, not Redis.** One instance needs no network hop. With several instances, Redis (or
  short TTLs) would keep caches consistent. Only data that can't go stale (wallet ownership) or is
  harmless if briefly stale (profiles) is cached.
- **Flyway owns the schema** (`ddl-auto: validate`). Migrations are never edited after being applied.

## Project layout

```
.
├── compose.yml                 # Postgres (+ app) for local runs
├── .env.example                # documented secrets for compose
├── postman/                    # Postman collection
├── .github/workflows/ci.yml    # build + tests + image build
└── wallet-service/             # Spring Boot application
    ├── Dockerfile              # multi-stage, layered, non-root
    └── src/main/java/com/vandank/wallet
        ├── api/                # controllers, DTOs (records), GlobalExceptionHandler
        ├── service/            # LedgerService, LedgerPostingService, queries, access policy
        ├── security/           # SecurityConfig, JWT issuing, user details, admin bootstrap
        ├── config/             # cache + OpenAPI configuration
        ├── ledger/ wallet/ user/   # JPA entities + repositories
        └── exception/          # domain exceptions
        resources/db/migration  # Flyway V1..V4
```
