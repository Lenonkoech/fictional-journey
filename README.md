# LedgerFlow

LedgerFlow is an evolving, learning-driven transaction ledger application that explores how
functional programming principles can be applied to financial software in Java.

The project is not limited to CRUD operations. Its focus is a reliable domain model with explicit
business rules, immutable state transitions, meaningful financial types, and predictable failure
handling. LedgerFlow is intended to grow incrementally from a small, well-tested value object into a
complete ledger with accounts, transfers, double-entry bookkeeping, persistence, and a REST API.

> **Current status:** The `Money` domain is implemented and tested. Limited `Account`,
> `LedgerEntry`, and supporting model scaffolding also exists, but the corresponding account and
> ledger workflows are not yet complete.

## Project Vision

LedgerFlow aims to demonstrate how functional-programming ideas inspired by Scala and libraries such
as Cats can shape a practical Java application. The long-term domain includes:

- Account creation and management.
- Deposits and withdrawals.
- Transfers between accounts.
- Transaction recording and lifecycle tracking.
- Double-entry bookkeeping.
- Transaction posting and reversal.
- Account balances and financial reporting.
- Explicit overdraft, validation, and other business policies.

Correctness is the primary design constraint. Financial operations should be difficult to misuse,
easy to reason about, and independently testable from infrastructure.

## Core Objectives

LedgerFlow is being developed to:

1. Model money and ledger concepts with expressive domain types and value objects.
2. Keep domain invariants close to the objects that own them.
3. Replace unexpected control flow with typed outcomes where business failure is expected.
4. Build state changes as transformations that return new immutable values.
5. Isolate application and infrastructure concerns from the domain core.
6. Expand capabilities through small, testable development milestones.
7. Document financial rules and architectural trade-offs as the project evolves.

## Technology Stack

The versions below reflect the current `pom.xml`:

| Technology | Version | Current role |
| --- | ---: | --- |
| Java | 25 | Primary language and compiler release |
| Eclipse Temurin JDK | 25 | Intended Java runtime and build JDK |
| Maven | 3.10.2 wrapper distribution | Build and dependency management |
| Spring Boot | 3.5.7 | Application bootstrap, web, and validation foundations |
| Vavr | 1.1.0 | Functional values, validations, and immutable collection types |
| JUnit 5 | Managed by Spring Boot | Unit and Spring context testing |
| AssertJ | 3.27.7 | Fluent domain assertions |
| Mockito | 5.21.0 | Planned application-layer dependency isolation |
| Spotless Maven Plugin | 3.11.0 | Automated formatting verification |
| Google Java Format | 2.0.0 | Java formatting convention |

The project also declares Spring Boot Web and Validation starters and `lombok` as an optional
dependency. PostgreSQL and persistence libraries are not currently present.

## Architectural Principles

### Functional Core, Imperative Shell

LedgerFlow follows a functional-core/imperative-shell direction:

- Pure domain rules, calculations, and immutable models belong in the core.
- Expected domain failures are values returned to callers.
- HTTP handling, persistence, configuration, startup, and external integrations remain outside the
  core.
- Spring is currently used to bootstrap and test the application; the implemented `Money` behavior
  does not depend on Spring.

The application currently has a domain-only implementation footprint. Ports, adapters, use cases,
repositories, and REST controllers are roadmap work rather than implemented layers.

### Immutability

Domain models should represent a state at a point in time. Operations construct new values rather
than mutating an existing object in place. The current `Money` operations, for example, return a new
`Money` result for addition, subtraction, and conversion.

Arithmetic can produce a negative `Money` value. `Money.create()` rejects a negative input amount,
but `subtract()` may return a negative balance. Deciding whether a negative balance is allowed is an
account or transaction policy, not a universal constraint of the monetary value object.

### Explicit Error Handling

Expected business failures should be represented in types rather than hidden behind exceptions.
LedgerFlow uses Vavr constructs as follows:

| Type | Intended use |
| --- | --- |
| `Either<L, R>` | Operations with one expected failure or success, such as currency-incompatible arithmetic |
| `Validation<E, T>` | Validated construction and accumulation of independent input errors |
| `Option<T>` | Explicitly optional values, such as a ledger-entry description or update timestamp |
| `Try<T>` | Exceptional integration boundaries where evaluation may throw |

Exceptions remain appropriate at genuinely exceptional boundaries; they should not be the default
mechanism for ordinary validation or business-rule failures.

### Immutable Collections

Vavr collection types should be preferred in domain and application code. Immutable collections
make aggregate state easier to share, test, and reason about. Mutable Java collections and
unnecessary Stream-based transformations should be avoided in business logic.

### Domain-Driven Design

Financial concepts should have names and types that reflect their business meaning:

- Value objects such as `Money` protect monetary operations.
- Domain records and enums represent domain state without framework coupling.
- Business rules stay beside the models that own them.
- Persistence formats and transport models should not leak into domain behavior.
- Policies that vary by aggregate or use case belong at that level rather than inside a generic
  value object.

## Project Structure

The current source layout is:

```text
LedgerFlow/
├── pom.xml
├── mvnw
├── mvnw.cmd
└── src/
    ├── main/
    │   ├── java/
    │   │   └── com/LedgerFlow/
    │   │       ├── AppApplication.java
    │   │       ├── domain/
    │   │       │   ├── account/
    │   │       │   │   ├── Account.java
    │   │       │   │   ├── AccountErrors.java
    │   │       │   │   └── AccountStatus.java
    │   │       │   ├── ledgerEntry/
    │   │       │   │   ├── LedgerEntry.java
    │   │       │   │   ├── LedgerEntryErrors.java
    │   │       │   │   └── TransactionType.java
    │   │       │   └── money/
    │   │       │       ├── ExchangeRate.java
    │   │       │       ├── Money.java
    │   │       │       └── MoneyErrors.java
    │   │       └── util/
    │   │           ├── Auditable.java
    │   │           └── NamedLogger.java
    │   └── resources/
    │       └── application.yaml
    └── test/
        └── java/
            └── com/LedgerFlow/
                ├── AppApplicationTests.java
                └── domain/money/MoneyTest.java
```

This is the actual structure at present. Additional application, persistence, and API packages will
be introduced only as their roadmap milestones are implemented.

## Implemented Functionality

### Money Value Object

`Money` stores an ISO `Currency` and a `BigDecimal` amount. Its construction and operations expose
typed outcomes:

- `Money.create(Currency, BigDecimal)` uses Vavr `Validation` and returns a sequence of domain
  errors when multiple independent inputs are invalid.
- A missing amount is rejected with `MoneyErrors.MissingAmount`.
- A negative construction amount is rejected with `MoneyErrors.NegativeAmount`.
- A missing currency is rejected with `MoneyErrors.MissingCurrency`.
- Addition, subtraction, and comparison require compatible currencies and return
  `MoneyErrors.CurrencyMismatch` when they do not match.
- Addition and subtraction return a new `Money` value.
- Comparison returns the underlying `BigDecimal` comparison result for values in the same
  currency.
- Conversion uses an `ExchangeRate`, validates that its base currency matches the source money,
  applies the rate, and rounds to the target currency's default fraction digits using
  `RoundingMode.HALF_UP`.
- `isPositive()`, `isZero()`, and `isNegative()` expose the sign of the represented amount.
- `ArithmeticError` is declared as part of the `MoneyErrors` algebra for future arithmetic failure
  modelling; current arithmetic methods do not return it.

The typed error types currently declared by the money domain are records implementing the
`MoneyErrors` interface.

### Limited Domain Scaffolding

The repository also contains early model scaffolding:

- `Account` supports validated construction from a name and currency, assigns a generated UUID and
  `ACTIVE` status, and records creation time through `Auditable`.
- Account name validation rejects blank names and names longer than 100 characters.
- `LedgerEntry` contains an entry identifier, account identifier, transaction type, amount,
  optional description, and audit data. Its factory validates the account identifier and
  transaction type.
- `TransactionType` defines `DEBIT` and `CREDIT`.
- `Auditable` provides immutable created and updated timestamps.

These types do not yet constitute complete account or ledger workflows. For example, deposits,
withdrawals, overdraft policies, balances, ledger transactions, posting, balancing, and reversal are
not implemented. There are currently no account or ledger-entry tests.

### Application Bootstrap

`AppApplication` is a Spring Boot application entry point. The current configuration sets the
application name to `app`. No REST endpoints, persistence integration, or security configuration are
implemented.

## Development Roadmap

The roadmap is intentionally incremental. Milestones describe target capabilities; the presence of
early model files does not by itself mean a milestone is complete.

| Milestone | Status | Scope |
| --- | --- | --- |
| PR-1: Base Domains and Tests | Implemented | `Money`, exchange rates, typed errors, and focused domain tests |
| PR-2: Account Domain and Tests | Planned completion | `Account`, `AccountId`, `AccountType`, `AccountStatus`, account validation and typed `AccountErrors`; deposits, withdrawals, balances, closure, and overdraft policy |
| PR-3: Ledger Domain and Tests | Planned | `LedgerEntry`, `LedgerTransaction`, debit and credit entries, double-entry posting, and reversals; enforce that total debits equal total credits for each posted transaction |
| PR-4: Transaction Domain | Planned | Transfers, lifecycle management, transaction status, and idempotency |
| PR-5: Application Layer | Planned | Use cases, commands, application services, and ports |
| PR-6: Persistence | Planned | PostgreSQL persistence and repository implementations while keeping the domain independent |
| PR-7: REST API | Planned | Spring Boot REST endpoints over the application layer |
| PR-8: Integration and Reliability | Planned | Integration testing, Testcontainers, transaction atomicity, and concurrency tests |

## Testing Strategy

The current suite contains 17 passing test cases: 16 nested `Money` tests plus the Spring application
context test.

Tests use JUnit 5 nested classes, inspired by the grouping style commonly used in Scala PlaySpec:

```java
@DisplayName("Money")
class MoneyTest {

  @Nested
  @DisplayName("Validation")
  class ValidationTests {
    // Validation tests
  }

  @Nested
  @DisplayName("Arithmetic")
  class ArithmeticTests {
    // Arithmetic tests
  }
}
```

Domain tests should cover:

- Valid and invalid inputs.
- Accumulated independent validation errors.
- Expected typed error variants.
- Financial arithmetic and rounding.
- Currency compatibility.
- Domain invariants and state transitions.
- Boundary cases and policy edge cases.
- Domain behavior independently of infrastructure.

AssertJ is the preferred assertion library because it keeps failure messages and financial
comparisons readable. Mockito is available for application-layer tests where collaborators behind
ports need to be isolated. It should not be necessary for pure domain tests.

## Getting Started

### Prerequisites

- Java 25. Eclipse Temurin 25 is the intended JDK distribution.
- Maven.
- Git.

The Maven wrapper is configured to use Maven 3.10.2 and can be used as `./mvnw` in place of `mvn`.

Confirm the active JDK before building:

```bash
java -version
mvn -version
```

Both the Java runtime and the Maven build should report Java 25.

### Clone the Repository

```bash
git clone https://github.com/Lenonkoech/fictional-journey.git
cd fictional-journey
```

## Build and Development Commands

```bash
# Apply formatting
mvn spotless:apply

# Run tests
mvn test

# Verify formatting
mvn spotless:check

# Perform a complete clean build and verification
mvn clean verify

# Run the Spring Boot application
mvn spring-boot:run
```

`spotless:check` is also bound to Maven's `verify` phase, so a complete verification covers both the
build and Java formatting.

## Engineering Conventions

- Prefer immutable objects and records for domain values.
- Use `BigDecimal` and an explicit currency for monetary calculations; do not use floating-point
  types for money.
- Prefer Vavr `Validation`, `Either`, `Option`, and immutable collections where they communicate
  the contract clearly.
- Model expected business failures explicitly with typed errors.
- Keep Spring, HTTP, serialization, and persistence details outside domain objects.
- Keep domain construction controlled through validated factories when invariants must be
  enforced.
- Treat negative-money policy as an account or aggregate rule rather than a `Money` construction
  rule for arithmetic results.
- Keep functions deterministic wherever possible. Inject time-dependent or external inputs such as
  `Clock`.
- Test a domain behavior before introducing its infrastructure integration.
- Run `mvn spotless:apply` before verification. Google Java Format is enforced by Spotless.
- Keep each milestone focused and do not add infrastructure that the current domain capability does
  not require.

## Contribution and Development Workflow

LedgerFlow is developed as an educational project, but contributions should follow the same
discipline expected of production financial software:

1. Select a single domain capability or invariant to implement.
2. Work on a focused branch, naming it for the milestone or behavior.
3. Add or update domain tests for success, failure, and edge cases.
4. Keep framework and persistence concerns out of the functional core.
5. Apply formatting and run the complete verification:

   ```bash
   mvn spotless:apply
   mvn clean verify
   ```

6. Describe which behavior is implemented, which invariants are protected, and which later
   milestone concerns remain out of scope.

Changes should remain reviewable and avoid prematurely implementing later roadmap layers.

## Project Status

LedgerFlow is in an early domain-modelling stage. It currently provides a tested `Money` value
object, a bootable Spring application, and partial account and ledger-entry models.

It does **not yet** provide account balances or operations, complete transaction workflows,
double-entry posting, reversals, reporting, PostgreSQL persistence, REST endpoints, authentication,
idempotency, or concurrency guarantees. Those capabilities are planned for later milestones and
should not be assumed to be available.
