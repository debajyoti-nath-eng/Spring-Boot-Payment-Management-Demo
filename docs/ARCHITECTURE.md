# Architecture

## System context

`spring-boot-payment-management` is a standalone Spring Boot REST application. It exposes a versioned HTTP API,
uses Spring Data JPA for persistence and can run against H2 or PostgreSQL. The payment gateway is a deterministic
in-process simulator; it does not call an external processor or accept real card data.

```text
HTTP client
  |
  v
Correlation / security filters
  |
  v
REST controllers -> Bean Validation -> DTOs
  |
  v
Services -> transaction boundaries -> simulated gateway
  |
  v
Spring Data repositories (derived, JPQL, native)
  |
  v
JPA entities / Hibernate
  |
  v
H2 (default) or PostgreSQL (postgres profile)
```

## Package boundaries

| Package | Responsibility |
|---|---|
| `config` | HTTP filters, auditing, clock, OpenAPI metadata and typed application properties |
| `controller` | REST routing, HTTP headers, status codes, pagination and ProblemDetail responses |
| `dto` | Immutable request/response records and report projections |
| `entity` | Persistence model, lifecycle enums and optimistic-lock/audit metadata |
| `repository` | Data access, derived queries and JPQL/native queries |
| `service` | Business rules, transaction orchestration, gateway calls and ledger writes |
| `validation` | Currency/card-details constraints and validation groups |
| `exception` | Domain exceptions and centralized RFC 9457 error mapping |
| `util` | Cross-cutting safe logging helpers |

## Request flow

1. `CorrelationIdFilter` creates or propagates `X-Correlation-Id` and adds it to the response and MDC.
2. `SecurityHeadersFilter` adds browser security headers and disables caching for API responses.
3. Controllers validate input, enforce HTTP preconditions and delegate to services.
4. Services enforce domain transitions and wrap database/gateway operations in transactions.
5. Repositories execute queries and retain mappings to DTO/report views.
6. `GlobalExceptionHandler` converts validation and domain failures into `application/problem+json`.

## Persistence

Flyway owns the schema. Hibernate validation is enabled through `spring.jpa.hibernate.ddl-auto=validate`; it does
not mutate the database schema. Flyway loads:

- vendor DDL from `db/migration/h2` or `db/migration/postgresql`;
- portable demo seed data from `db/migration/common`;
- a schema named `payment_mgmt` for the PostgreSQL profile.

Every mutable entity uses an optimistic `@Version`. JPA auditing supplies creation/update timestamps and operators.
Read-only ledger rows are immutable in the JPA mapping. Sequences use a pooled allocation of 50 and reserve ID
ranges separately from seeded records.

## Database profiles

| Profile | Database | Default location | Activation |
|---|---|---|---|
| default | H2 in-memory | `jdbc:h2:mem:paymentdb` | none |
| `postgres` | PostgreSQL | `localhost:5432/testdb`, schema `payment_mgmt` | `-Dspring-boot.run.profiles=postgres` |

PostgreSQL uses `DB_PASSWORD` from the environment; `DB_URL` and `DB_USERNAME` have defaults. No password is stored
in `application.yml` or source files.

## Data and transaction conventions

- Money is `BigDecimal` with currency and scale-based validation.
- Payment, refund and ledger mutations occur inside transactional service methods.
- `REQUIRES_NEW` records a payment failure independently of a request that may fail.
- `MANDATORY` prevents ledger writes outside a caller transaction.
- Pessimistic locks protect selected payment operations; optimistic version checks support HTTP ETags.
- `SUPPORTS` and read-only settings are used for reporting services.

## HTTP and API behavior

- REST resources use `/api/v1`.
- Idempotent create operations use `Idempotency-Key`.
- Conditional reads/updates use `If-None-Match`, `If-Match` and `ETag`.
- 201 responses include `Location`.
- Paging is capped and sorting is allow-listed.
- Method and state support are exposed through explicit `HEAD`/`OPTIONS` behavior.
- The full contract is available in `/docs/openapi.yaml` and live at `/v3/api-docs.yaml`.

## Observability and operations

The actuator exposes health and build information only. Health details and stack traces are not exposed to callers.
The correlation identifier joins request logs and error bodies. Security headers such as CSP,
`X-Content-Type-Options`, `X-Frame-Options`, HSTS and cache controls are applied centrally.

Deployment artifacts are an executable Spring Boot jar and the committed OpenAPI document. The application requires
Java 17 or later and Maven 3.9 or later for builds.

