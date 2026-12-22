# LedgerFlow

LedgerFlow is a Java 25 financial ledger demonstrating immutable domain modeling, typed functional
outcomes, double-entry posting, transactional persistence, and a Spring REST API.

## Capabilities

- Immutable `Money` and `ExchangeRate` values with currency-safe arithmetic and Vavr outcomes.
- Account creation, deposits, withdrawals, overdraft policy, suspension, reactivation, and closure.
- Double-entry `LedgerEntry` and `LedgerTransaction` values. Posting requires at least one debit
  and one credit, one currency, positive entries, and equal total debits and credits.
- Immutable reversals that preserve the original transaction and generate opposite entries.
- Transfer lifecycle (`PENDING`, `POSTED`, `FAILED`, `REVERSED`) and idempotency keys.
- Application commands, use cases, services, repositories, idempotency, and unit-of-work ports.
- PostgreSQL repositories, Flyway schema migration, row locking, advisory idempotency locks, and
  transaction-local double writes to the transfer, account, ledger, and outbox tables.
- REST endpoints with validation and modeled HTTP error responses.
- A transactional outbox. When RabbitMQ is enabled, a scheduled dispatcher publishes pending
  transfer events and marks them published.
- Optional Redis idempotency lookup cache. PostgreSQL remains authoritative, and Redis failures
  safely fall back to the database.

## Architecture

```text
com.LedgerFlow
├── domain          # account, money, ledger, transfer; framework-independent
├── application     # commands, ports, modeled errors, services, use cases
├── infrastructure  # JDBC, Spring transactions, Redis, RabbitMQ, outbox
└── api             # REST request/response models and controllers
```

Domain construction and state transitions use immutable records/value objects and Vavr `Validation`,
`Either`, and `Option`. Expected business failures are returned as typed values. Framework-specific
details do not enter the domain.

## API

Base path: `/api/v1`.

| Method | Path | Purpose |
| --- | --- | --- |
| `POST` | `/accounts` | Create an account |
| `GET` | `/accounts/{id}` | Read an account and balance |
| `POST` | `/accounts/{id}/deposits` | Deposit into an account |
| `POST` | `/accounts/{id}/withdrawals` | Withdraw from an account |
| `POST` | `/transfers` | Post a transfer; requires `Idempotency-Key` header |
| `GET` | `/transfers/{id}` | Read a transfer |
| `POST` | `/transfers/{id}/reversal` | Reverse a posted transfer |

Create account:

```json
{
  "name": "Operating",
  "type": "CHECKING",
  "currency": "KES",
  "overdraftLimit": 0
}
```

Transfer:

```json
{
  "sourceAccountId": "6c3d82f0-7c5e-4e77-8f04-6f8b7c5fb20a",
  "destinationAccountId": "b9a1a4d3-b2d0-4be0-bf9f-e4fb9c4c7b58",
  "currency": "KES",
  "amount": 125.25
}
```

Repeating a key with the same financial request returns the existing transfer. Reusing a key for a
different request returns `409 Conflict`.

## Persistence and Reliability

Flyway creates:

- `accounts`
- `ledger_transactions`
- `ledger_entries`
- `transfers`
- `outbox_events`

Account rows are locked in UUID order to avoid transfer deadlocks. PostgreSQL advisory transaction
locks serialize work for the same idempotency key even when the requests use different accounts.
The transfer path persists account changes, balanced ledger entries, transfer state, and an outbox
event in one Spring/JDBC transaction.

The RabbitMQ dispatcher provides at-least-once delivery from the outbox. Consumers should deduplicate
on `transferId` and event type if required.

## Technology

| Technology | Role |
| --- | --- |
| Java 25 / Maven 3.10.2 | Build and runtime |
| Spring Boot 3.5.7 | Application, web, validation, JDBC, Redis, and AMQP foundations |
| Vavr 1.1.0 | Immutable collections and typed outcomes |
| PostgreSQL 17 / Flyway | Durable storage and schema versioning |
| Redis 7 | Optional idempotency cache |
| RabbitMQ 4 | Optional outbox event delivery |
| JUnit 5, AssertJ, Mockito, Testcontainers | Unit and PostgreSQL integration tests |
| Spotless / Google Java Format | Java formatting |

## Development Infrastructure

Start PostgreSQL, Redis, and RabbitMQ:

```bash
docker compose -f deployments/docker-compose.yml up -d
```

Development-only credentials are `ledgerflow` / `ledgerflow` and the default services expose
PostgreSQL `5432`, Redis `6379`, RabbitMQ `5672`, and RabbitMQ management `15672`. Data is retained in
named volumes.

Run with all optional adapters:

```bash
SPRING_PROFILES_ACTIVE=local ./mvnw spring-boot:run
```

The `local` profile enables Redis and RabbitMQ. The default profile remains usable without either
service because PostgreSQL and the transactional outbox are authoritative.

Configuration may be overridden with `DB_URL`, `DB_USERNAME`, `DB_PASSWORD`, `REDIS_HOST`,
`REDIS_PORT`, `REDIS_PASSWORD`, `RABBITMQ_HOST`, `RABBITMQ_PORT`, `RABBITMQ_USERNAME`, and
`RABBITMQ_PASSWORD`.

## Build and Tests

Java 25 is required.

```bash
./mvnw spotless:apply
./mvnw test
./mvnw spotless:check
./mvnw clean verify
```

Focused tests cover:

- Ledger balancing, mixed currencies, posting state, and reversals.
- Transfer lifecycle and idempotency matching.
- Application-level balance updates and failure persistence.
- REST validation and response mapping.
- PostgreSQL migration, idempotent API behavior, outbox writes, and concurrent duplicate keys.

Testcontainers integration tests run when Docker is available and are skipped otherwise.
