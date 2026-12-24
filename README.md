# LedgerFlow

LedgerFlow is a functional financial ledger application built with Java 25, Spring Boot, and Vavr.

The project demonstrates how functional programming principles, domain-driven design, and reliable transaction-processing patterns can be applied to financial software.

It focuses on immutable domain modeling, explicit business rules, double-entry bookkeeping, transactional persistence, and predictable error handling.

## Features

- **Money and currencies:** Immutable monetary values, currency-safe arithmetic, and exchange-rate conversion.
- **Account management:** Account creation, deposits, withdrawals, overdraft policies, suspension, reactivation, and closure.
- **Double-entry bookkeeping:** Debit and credit entries, balanced ledger transactions, posting, and reversals.
- **Transfers:** Account-to-account transfers with explicit lifecycle management and idempotency.
- **Transactional persistence:** PostgreSQL repositories, Flyway migrations, and Spring-managed database transactions.
- **Concurrency control:** Account row locking and PostgreSQL advisory locks for idempotency.
- **REST API:** Account and transfer endpoints with request validation and structured error responses.
- **Transactional outbox:** Persistent transfer events and scheduled publication through RabbitMQ.
- **Redis integration:** Optional idempotency lookup caching with PostgreSQL as the authoritative store.
- **Containerized infrastructure:** Docker Compose, a multi-stage Java Docker build, and an Nginx reverse proxy with local HTTPS configuration.

## Architecture

LedgerFlow follows a layered architecture built around a functional core and an imperative shell.

```text
com.LedgerFlow
├── domain
│   ├── account
│   ├── money
│   ├── ledger
│   └── transfer
│
├── application
│   ├── command
│   ├── error
│   ├── port
│   ├── service
│   └── usecase
│
├── infrastructure
│   ├── cache
│   ├── config
│   ├── messaging
│   ├── outbox
│   └── persistence
│
└── api
    ├── controllers
    └── dto
```

### Layer responsibilities

| Layer | Responsibility |
|---|---|
| Domain | Financial models, value objects, business rules, and invariants. |
| Application | Commands, use cases, application services, and ports. |
| Infrastructure | JDBC repositories, transactions, Redis, RabbitMQ, and outbox processing. |
| API | REST controllers, request DTOs, response DTOs, and HTTP error mapping. |

### Functional Core, Imperative Shell

The domain layer is independent of Spring and infrastructure.

Application services coordinate domain operations through interfaces defined as application ports. Infrastructure implementations provide database access, transaction management, caching, and messaging.

This separation allows financial rules to be tested independently of external systems.

## Domain Model

### Money

`Money` represents a monetary amount associated with an ISO currency.

It uses `BigDecimal` for financial arithmetic and provides:

- Currency-aware addition and subtraction.
- Currency compatibility checks.
- Monetary comparisons.
- Exchange-rate conversion.
- Explicit validation and typed domain errors.
- Positive, zero, and negative amount checks.

Invalid monetary operations return typed outcomes rather than relying on exceptions for ordinary business failures.

### Accounts

Accounts are immutable domain records with:

- Generated account identifiers.
- Account names and account types.
- An associated currency.
- A monetary balance.
- An account status.
- An overdraft policy.
- Creation and update audit information.

Supported domain operations include:

- Account creation.
- Deposits.
- Withdrawals.
- Overdraft enforcement.
- Suspension.
- Reactivation.
- Closure.

Account operations return new account values and preserve the original instance.

A withdrawal can result in a negative balance when the account's overdraft policy permits it.

An account can only be closed when its balance is zero.

### Double-Entry Ledger

The ledger records financial transactions using debit and credit entries.

`LedgerTransaction` supports:

- Draft transaction creation.
- Transaction posting.
- Double-entry validation.
- Transaction reversal.

Before posting, the ledger validates that:

1. The transaction is in a valid posting state.
2. It contains at least two entries.
3. All entries use the same currency.
4. Total debits equal total credits.

A posted transaction cannot be modified through ordinary posting operations.

### Transaction Reversals

Ledger transactions are reversed by generating a new transaction with opposite entry directions.

The original transaction is retained and marked as reversed. The reversal references the original transaction, preserving transaction history.

### Transfers

Transfers move funds between two accounts.

The transfer lifecycle is represented by:

| Status | Description |
|---|---|
| `PENDING` | Transfer has been created but not posted. |
| `POSTED` | Transfer has been successfully processed. |
| `FAILED` | Transfer processing has failed. |
| `REVERSED` | A previously posted transfer has been reversed. |

Transfer processing coordinates:

- Source account withdrawal.
- Destination account deposit.
- Ledger transaction creation.
- Ledger posting.
- Transfer state updates.
- Outbox event creation.

Self-transfers are rejected.

## Functional Programming

LedgerFlow uses Vavr to introduce functional programming constructs into Java.

| Construct | Usage |
|---|---|
| `Validation<E, T>` | Validated construction and accumulation of validation errors. |
| `Either<L, R>` | Explicit success or failure results. |
| `Option<T>` | Representation of optional values. |
| Vavr collections | Immutable collection operations. |

The project follows these conventions:

- Prefer immutable records and value objects.
- Avoid mutating domain state.
- Represent expected business failures using typed errors.
- Keep framework-specific concerns outside the domain.
- Use `BigDecimal` instead of floating-point types for monetary calculations.
- Inject `Clock` for deterministic time-dependent domain operations.

## REST API

The REST API uses the `/api/v1` base path for account and transfer operations.

### Health Check

| Method | Endpoint | Description |
|---|---|---|
| `GET` | `/api/health` | Returns application health information. |

### Account Endpoints

| Method | Endpoint | Description |
|---|---|---|
| `POST` | `/api/v1/accounts` | Create an account. |
| `GET` | `/api/v1/accounts/{id}` | Retrieve an account and its balance. |
| `POST` | `/api/v1/accounts/{id}/deposits` | Deposit funds. |
| `POST` | `/api/v1/accounts/{id}/withdrawals` | Withdraw funds. |

Account creation example:

```http
POST /api/v1/accounts
Content-Type: application/json
```

```json
{
  "name": "Operating Account",
  "type": "CHECKING",
  "currency": "KES",
  "overdraftLimit": 0
}
```

The account type defaults to `CHECKING` when omitted, and the overdraft limit defaults to zero.

Deposit or withdrawal example:

```json
{
  "amount": 2500.00
}
```

### Transfer Endpoints

| Method | Endpoint | Description |
|---|---|---|
| `POST` | `/api/v1/transfers` | Initiate a transfer. |
| `GET` | `/api/v1/transfers/{id}` | Retrieve transfer details. |
| `POST` | `/api/v1/transfers/{id}/reversal` | Reverse a posted transfer. |

Transfer example:

```http
POST /api/v1/transfers
Idempotency-Key: transfer-request-001
Content-Type: application/json
```

```json
{
  "sourceAccountId": "6c3d82f0-7c5e-4e77-8f04-6f8b7c5fb20a",
  "destinationAccountId": "b9a1a4d3-b2d0-4be0-bf9f-e4fb9c4c7b58",
  "currency": "KES",
  "amount": 125.25
}
```

### Idempotency

Transfer creation requires an `Idempotency-Key` header.

The application handles repeated requests as follows:

| Scenario | Behavior |
|---|---|
| New idempotency key | Processes the transfer. |
| Same key and same financial request | Returns the existing transfer. |
| Same key and different financial request | Returns `409 Conflict`. |
| Previously failed transfer | Returns a previously processed error. |

Idempotency validation considers the source account, destination account, amount, currency, and key.

## Persistence

PostgreSQL is the primary persistence layer.

Flyway manages the database schema.

The initial migration creates the following tables:

| Table | Responsibility |
|---|---|
| `accounts` | Account information, balances, status, and overdraft limits. |
| `ledger_transactions` | Ledger transaction records and reversal references. |
| `ledger_entries` | Debit and credit entries. |
| `transfers` | Transfer details, status, and idempotency keys. |
| `outbox_events` | Events awaiting publication. |

### Transaction Management

`SpringUnitOfWork` uses Spring's `TransactionTemplate` to execute application operations within database transactions.

For a successful transfer, the application persists the following together:

1. Updated source account.
2. Updated destination account.
3. Posted ledger transaction and entries.
4. Posted transfer.
5. Corresponding outbox event.

Account records are locked using `SELECT ... FOR UPDATE`.

Transfer processing acquires account locks in UUID order to reduce deadlock risk.

PostgreSQL advisory transaction locks serialize requests using the same idempotency key.

## Transactional Outbox and Messaging

LedgerFlow implements the transactional outbox pattern to coordinate database transactions with asynchronous event publishing.

Transfer events are stored in PostgreSQL as part of the transaction that processes the transfer.

The event publisher currently records:

- `transfer.posted`
- `transfer.reversed`

When RabbitMQ integration is enabled, a scheduled dispatcher:

1. Retrieves unpublished events from `outbox_events`.
2. Locks selected rows using `FOR UPDATE SKIP LOCKED`.
3. Publishes event payloads to the `ledgerflow.events` exchange.
4. Marks successfully published events with `published_at`.

The configured exchange is:

```text
ledgerflow.events
```

The configured queue is:

```text
ledgerflow.transfer.events
```

The current queue binding uses the `transfer.reversed` routing key.

The outbox dispatcher provides at-least-once publication behavior. Consumers should account for possible duplicate deliveries and implement idempotent processing.

## Redis Idempotency Cache

Redis provides an optional lookup cache for transfer idempotency.

The cache stores a mapping between an idempotency key and its transfer identifier.

Cache entries have a 24-hour TTL.

PostgreSQL remains authoritative:

- Database records are checked when the cache does not contain an entry.
- Redis lookup failures fall back to PostgreSQL.
- Redis write failures do not invalidate the persisted transfer.
- A no-op cache implementation is available when Redis integration is disabled.

## Technology Stack

| Technology | Version | Purpose |
|---|---|---|
| Java | 25 | Primary language. |
| Maven | 3.10.2 | Build and dependency management. |
| Spring Boot | 3.5.7 | Application framework. |
| Vavr | 1.1.0 | Functional programming constructs. |
| PostgreSQL | 17 | Primary relational database. |
| Flyway | Managed by dependencies | Database migrations. |
| Redis | 7 | Optional idempotency caching. |
| RabbitMQ | 4 | Asynchronous event publishing. |
| H2 | Managed by Spring Boot | Test database. |
| JUnit 5 | Spring Boot managed | Automated testing. |
| AssertJ | 3.27.7 | Fluent assertions. |
| Mockito | 5.21.0 | Mocking and application-layer tests. |
| Testcontainers | Spring Boot managed | PostgreSQL integration testing. |
| Spotless | 3.11.0 | Code formatting. |
| Google Java Format | 2.0.0 | Java formatting convention. |

## Getting Started

### Prerequisites

- Java 25 (Eclipse Temurin recommended).
- Docker Engine.
- Docker Compose.
- Git.

The Maven wrapper is configured to use Maven 3.10.2.

Verify your Java installation:

```bash
java -version
./mvnw -version
```

### Clone the Repository

```bash
git clone https://github.com/Lenonkoech/fictional-journey.git
cd fictional-journey
```

### Start Infrastructure

The Compose configuration is located at:

```text
infrastructure/compose.yml
```

Create a local environment file at `infrastructure/.env` containing the required local credentials:

```dotenv
DB_PASSWORD=ledgerflow
RABBITMQ_PASSWORD=ledgerflow
```

Start the infrastructure services:

```bash
docker compose \
  --env-file infrastructure/.env \
  -f infrastructure/compose.yml \
  up -d postgres redis rabbitmq
```

The development services expose:

| Service | Host port | Container port |
|---|---:|---:|
| PostgreSQL | `5432` | `5432` |
| Redis | `6378` | `6379` |
| RabbitMQ | `5672` | `5672` |
| RabbitMQ Management | `15672` | `15672` |

The Compose configuration uses named volumes for PostgreSQL, Redis, and RabbitMQ data.

### Run the Application

To run the application with Redis and RabbitMQ integrations enabled, use the local profile:

```bash
SPRING_PROFILES_ACTIVE=local \
REDIS_PORT=6378 \
./mvnw spring-boot:run
```

The default application configuration uses PostgreSQL as the primary database and disables optional Redis and RabbitMQ integrations.

The local profile enables both integrations.

### Configuration

The application supports the following environment variables:

| Variable | Description |
|---|---|
| `DB_URL` | PostgreSQL JDBC URL. |
| `DB_USERNAME` | PostgreSQL username. |
| `DB_PASSWORD` | PostgreSQL password. |
| `REDIS_HOST` | Redis hostname. |
| `REDIS_PORT` | Redis port. |
| `REDIS_PASSWORD` | Redis password. |
| `RABBITMQ_HOST` | RabbitMQ hostname. |
| `RABBITMQ_PORT` | RabbitMQ port. |
| `RABBITMQ_USERNAME` | RabbitMQ username. |
| `RABBITMQ_PASSWORD` | RabbitMQ password. |
| `LEDGERFLOW_REDIS_ENABLED` | Enables or disables Redis integration. |
| `LEDGERFLOW_RABBIT_ENABLED` | Enables or disables RabbitMQ integration. |

## Docker and Nginx

The repository includes a multi-stage Java Docker build.

The build stage uses Eclipse Temurin 25 JDK Alpine to compile the application. The runtime stage uses the smaller Temurin 25 JRE Alpine image.

The runtime image:

- Contains the packaged application JAR.
- Runs under an unprivileged `ledgerflow` user.
- Exposes port `8080`.
- Configures JVM memory using `MaxRAMPercentage`.

Nginx is configured as a reverse proxy in the local infrastructure setup.

Its current configuration:

- Redirects HTTP traffic to HTTPS.
- Supports TLS 1.2 and TLS 1.3.
- Terminates HTTPS at Nginx.
- Proxies application requests to `app:8080`.
- Forwards the original host and proxy headers.

The included TLS certificate is intended for local development using `localhost`. It is self-signed and should not be used as a production certificate.

## Build and Testing

Apply formatting:

```bash
./mvnw spotless:apply
```

Run tests:

```bash
./mvnw test
```

Verify formatting:

```bash
./mvnw spotless:check
```

Run the complete build:

```bash
./mvnw clean verify
```

Spotless formatting verification is bound to Maven's `verify` phase.

### Testing Coverage

The test suite covers:

- Money validation and arithmetic.
- Account creation and validation.
- Deposits and withdrawals.
- Overdraft policy enforcement.
- Account lifecycle transitions.
- Double-entry ledger posting.
- Mixed-currency and unbalanced transaction rejection.
- Ledger transaction reversals.
- Transfer lifecycle and idempotency.
- Transfer failure handling.
- Transfer reversal behavior.
- REST request validation and response mapping.
- PostgreSQL persistence and Flyway migrations.
- Transfer atomicity and outbox event creation.
- Concurrent duplicate idempotency requests.

PostgreSQL integration tests use Testcontainers with PostgreSQL 17. They are configured to be disabled when Docker is unavailable.

H2 is also included as a test dependency.

## Engineering Principles

LedgerFlow follows these development conventions:

1. Keep domain objects immutable.
2. Use `BigDecimal` for monetary values.
3. Associate every monetary amount with an explicit currency.
4. Model expected business failures with typed errors.
5. Prefer Vavr functional types and immutable collections.
6. Keep framework dependencies outside the domain.
7. Enforce financial invariants before posting transactions.
8. Preserve transaction history through reversals.
9. Keep related financial database updates atomic.
10. Use idempotency to protect against duplicate transfer requests.
11. Keep PostgreSQL authoritative for financial state.
12. Test domain behavior independently of infrastructure.

## Project Status

LedgerFlow has progressed from foundational value objects to a working functional ledger implementation.

The repository currently includes:

- Money and account domain models.
- Ledger transactions and reversals.
- Transfer lifecycle and processing.
- Application services and use-case interfaces.
- PostgreSQL persistence and Flyway migrations.
- REST API endpoints.
- Idempotency and concurrency controls.
- Transactional outbox integration.
- Optional Redis and RabbitMQ adapters.
- Docker and Nginx development infrastructure.
- Unit, API, and PostgreSQL integration tests.

The project remains an evolving learning-driven implementation focused on financial correctness, functional programming, and reliable backend architecture.
