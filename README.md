# Spring Boot Payment Management Demo

A proof-of-concept **Payment Management System** REST API built with Spring Boot 3.5 and Java 17.
It is a learning project: every class is documented with JavaDoc written for developers who are new to Spring,
and the code shows in one place most of what a real payment API needs:

- every kind of Spring REST endpoint: `GET`, `POST`, `PUT`, `PATCH`, `DELETE`, `HEAD` and `OPTIONS`
- `@PathVariable`, `@RequestParam`, `@RequestHeader` and `@RequestBody`, and `ResponseEntity` with correct status codes and `Location`
- **Idempotency-Key**, **X-Correlation-Id** and **ETag / If-Match / If-None-Match** headers
- paging, sorting (whitelisted), filtering, nested resources, state-transition actions and reports
- RFC 9457 **ProblemDetail** errors, Bean Validation with a custom validator and validation groups
- **JPQL** of every kind: joins, fetch joins, `GROUP BY` / `HAVING`, subqueries, `select new` DTOs, interface projections, bulk `@Modifying` updates and deletes, `@NamedQuery`, `countQuery`, dynamic sorting, pessimistic and optimistic locking, plus derived and native queries for contrast
- `@Transactional` propagation (`REQUIRED`, `REQUIRES_NEW`, `MANDATORY`, `SUPPORTS`) and isolation (`READ_COMMITTED`, `REPEATABLE_READ`) examples
- Flyway migrations, H2 by default and an optional PostgreSQL profile
- Swagger UI / OpenAPI 3.1 via springdoc, with the spec committed in [docs/openapi.yaml](docs/openapi.yaml)
- SAST (SpotBugs + FindSecBugs, PMD, SonarQube), SCA (OWASP Dependency-Check), secret scanning (Gitleaks) and DAST (OWASP ZAP)

> **No real card data, ever.** Payment methods are referenced by vault tokens (`tok_...`); the API keeps only the
> brand, the last four digits and the expiry. Logs never contain card numbers: anything that looks like a PAN is
> masked by `LogSanitizer`. The payment gateway is simulated.

---

## Contents

1. [Domain model](#domain-model)
2. [Architecture](#architecture)
3. [Feature-to-file map](#feature-to-file-map)
4. [Documentation](#documentation)
5. [Endpoints](#endpoints)
6. [Quick start](#quick-start)
7. [curl examples](#curl-examples)
8. [Errors](#errors)
9. [Database](#database)
10. [Tests and coverage](#tests-and-coverage)
11. [Security scans (SAST / SCA / DAST)](#security-scans-sast--sca--dast)
12. [Build, versions and plugins](#build-versions-and-plugins)
13. [License](#license)

---

## Domain model

```
Customer 1───* PaymentMethod          (tokenised card / bank account, masked, never a PAN)
    │                │
    └──1───* Payment *──1 Merchant
                │
                ├──1───* Refund
                └──1───* LedgerTransaction   (append-only, @Immutable)
```

Payment lifecycle (see `PaymentStatus.allowedTransitions`):

```
INITIATED ──authorize──▶ AUTHORIZED ──capture──▶ CAPTURED ──settle──▶ SETTLED
    │  ╲                     │
    │   ╲ decline            └──cancel──▶ CANCELLED (authorization voided)
    │    ▼
    │   FAILED
    └──cancel / expire──▶ CANCELLED
```

- Money is `BigDecimal` with scale 2 (`HALF_EVEN`) plus an ISO-4217 currency.
- Every entity has `@Version` (optimistic locking, exposed as the HTTP `ETag`) and JPA auditing (`createdAt`, `createdBy`, `updatedAt`, `updatedBy`). `createdBy` comes from the optional `X-Operator-Id` header and defaults to `system`.
- Payments and refunds carry a unique **idempotency key**, so a retried `POST` never charges twice.
- Every money movement (authorization, capture, void, refund, settlement) writes a `LedgerTransaction` row in the same database transaction.

## Architecture

```
HTTP ─▶ CorrelationIdFilter ─▶ SecurityHeadersFilter ─▶ @RestController  (controller/)
                                                         │  DTO records + Bean Validation (dto/, validation/)
                                                         ▼
                                                      @Service  (service/)    @Transactional boundaries
                                                         │                     PaymentGateway (simulated)
                                                         ▼
                                                      Spring Data JPA repositories (repository/)  JPQL / native
                                                         │
                                                         ▼
                                                      JPA entities (entity/) ─▶ H2 or PostgreSQL (Flyway)
Errors from any layer ─▶ GlobalExceptionHandler ─▶ RFC 9457 application/problem+json
```

```
src/main/java/com/example/payment
├── PaymentManagementApplication.java   entry point
├── config/        filters, OpenAPI, JPA auditing, Clock, typed properties
├── controller/    REST controllers, header names, sort whitelist, ETag helpers
├── dto/           request / response records, report DTOs (@Schema examples)
├── entity/        JPA entities and enums
├── exception/     custom exceptions + GlobalExceptionHandler
├── repository/    Spring Data repositories, JPQL, projections
├── service/       business logic, transactions, simulated gateway, ledger
├── util/          LogSanitizer
└── validation/    @ValidCurrency, @ValidCardDetails, validation groups
```

## Feature-to-file map

| Feature | Where to look |
|---|---|
| GET / POST / PUT / PATCH / DELETE | `controller/CustomerController`, `MerchantController`, `PaymentController` |
| Explicit `HEAD` | `CustomerController.existsByEmail` (`HEAD /customers?email=`), `PaymentController.head` |
| Explicit `OPTIONS` (`Allow` + allowed actions) | `PaymentController.options` |
| `@RequestHeader` Idempotency-Key | `PaymentController.create`, `RefundController.create`, `ApiHeaders` |
| X-Correlation-Id (MDC + response header) | `config/CorrelationIdFilter` |
| ETag, `If-None-Match` → 304, `If-Match` → 412 / 428 | `controller/ETags`, `PaymentController.get` / `patch`, `service/VersionCheck` |
| `Location` on 201 | every `create` method (`ServletUriComponentsBuilder`) |
| Paging + `PageResponse` | `dto/PageResponse`, `search` endpoints |
| Sort whitelist (no sorting by arbitrary columns) | `controller/SortWhitelist` |
| Nested resources | `PaymentMethodController` (`/customers/{id}/payment-methods`), `RefundController` (`/payments/{id}/refunds`) |
| State-transition actions | `PaymentController.authorize/capture/cancel/settle`, `entity/PaymentStatus` |
| Bulk operations | `PATCH /customers/status`, `POST /payments/settlements`, `POST /payments/expirations`, `DELETE /payments?olderThanDays=` |
| RFC 9457 ProblemDetail | `exception/GlobalExceptionHandler` |
| Custom validator | `validation/ValidCurrency` + `CurrencyValidator`, class-level `ValidCardDetails` + `CardDetailsValidator` |
| Validation groups | `validation/ValidationGroups`, `dto/MerchantRequest`, `MerchantController` (`@Validated(Create.class)`) |
| Method validation on headers / params | `@Pattern` on Idempotency-Key, `@Min/@Max` on paging params |
| JPQL join + fetch join + `countQuery` | `PaymentRepository.search`, `CustomerRepository.search` |
| `@NamedQuery` | `entity/Merchant` (`Merchant.findActiveByCountry`), `entity/Payment` (`Payment.findByPaymentRef`, `Payment.countByStatus`) |
| `select new` DTO + `GROUP BY` / `HAVING` | `PaymentRepository.summarizeByStatus`, `MerchantRepository.revenueReport`, `CustomerRepository.findTopSpenders`, `RefundRepository.summarizeByMerchant` |
| Subqueries (`NOT EXISTS`, correlated `AVG`) | `CustomerRepository.findCustomersWithoutPayments`, `PaymentRepository.findAboveMerchantAverage` |
| Interface projections | `MerchantSummaryView`, `LedgerBalanceView` (JPQL `CASE`), `DailyVolumeView` (native) |
| `@Modifying` bulk UPDATE / DELETE | `CustomerRepository.bulkUpdateStatus`, `PaymentRepository.markSettled`, `expireStaleInitiated`, `purgeClosedPayments`, `PaymentMethodRepository.clearOtherDefaults`, `deleteExpiredUnused` |
| Dynamic `Sort` | `PaymentRepository.findByCustomer(Long, Sort)` |
| Derived queries | `existsByEmailIgnoreCase`, `findByMerchantCode`, `findByIdempotencyKey`, ... |
| Native queries | `PaymentRepository.dailyVolumeByMerchant`, `LedgerTransactionRepository.findLatest` |
| Pessimistic lock (`SELECT ... FOR UPDATE`) | `PaymentRepository.findByIdForUpdate` (with lock timeout hint) |
| Optimistic lock + `OPTIMISTIC_FORCE_INCREMENT` | `AuditableEntity.version`, `CustomerRepository.findByIdForceIncrement` |
| `REQUIRES_NEW` (persist a decline although the request fails) | `service/PaymentFailureRecorder` |
| `MANDATORY` (ledger only inside a caller's transaction) | `service/LedgerService.record` |
| `REPEATABLE_READ` | `service/RefundService.refund` |
| `READ_COMMITTED` + timeout | `service/PaymentService.settleBatch` |
| `SUPPORTS` + `readOnly` | `service/ReportService` |
| Typed configuration | `config/PaymentProperties` (`payment.gateway.max-amount`, `payment.settlement.delay-hours`) |
| OpenAPI bean (info, contact, license, servers, tags) | `config/OpenApiConfig` |
| Security headers | `config/SecurityHeadersFilter` (`Cache-Control: no-store`, CSP, `X-Content-Type-Options`, ...) |
| PAN masking in logs | `util/LogSanitizer` |

## Documentation

| Document | Purpose |
|---|---|
| [Architecture](docs/ARCHITECTURE.md) | Runtime components, package boundaries, database strategy, request flow and operational concerns |
| [Business](docs/BUSINESS.md) | Domain rules, payment lifecycle, ledger, refund, idempotency and reporting behavior |
| [OpenAPI](docs/openapi.yaml) | Committed REST API contract |
| [Database migrations](src/main/resources/db/migration/README.md) | Flyway layout, schemas, seed data and vendor differences |

## Endpoints

Base URL: `http://localhost:8090`. Full details, schemas and examples are in Swagger UI.

### Customers

| Method | Path | Purpose | Success |
|---|---|---|---|
| GET | `/api/v1/customers?status=&country=&q=&page=&size=&sort=` | Search customers | 200 |
| HEAD | `/api/v1/customers?email=` | Is an e-mail registered? | 200 / 404 |
| POST | `/api/v1/customers` | Create | 201 + Location + ETag |
| GET | `/api/v1/customers/{id}?expand=paymentMethods` | Get one (`expand` uses a fetch join) | 200 / 304 |
| PUT | `/api/v1/customers/{id}` | Replace (`If-Match` optional) | 200 |
| PATCH | `/api/v1/customers/{id}` | Partial update | 200 |
| DELETE | `/api/v1/customers/{id}` | Delete (only without payments) | 204 / 409 |
| PATCH | `/api/v1/customers/status` | Bulk status change | 200 |
| GET | `/api/v1/customers/without-payments` | `NOT EXISTS` subquery | 200 |
| GET | `/api/v1/customers/{id}/payments?sort=` | Dynamic sort | 200 |

### Payment methods (nested under a customer)

| Method | Path | Purpose | Success |
|---|---|---|---|
| GET | `/api/v1/customers/{customerId}/payment-methods` | List | 200 |
| POST | `/api/v1/customers/{customerId}/payment-methods` | Add a tokenised card / bank account | 201 |
| GET | `/api/v1/customers/{customerId}/payment-methods/{id}` | Get one | 200 |
| PATCH | `/api/v1/customers/{customerId}/payment-methods/{id}` | Enable / disable | 200 |
| PUT | `/api/v1/customers/{customerId}/payment-methods/{id}/default` | Make default | 200 |
| DELETE | `/api/v1/customers/{customerId}/payment-methods/{id}` | Delete if unused | 204 / 409 |
| DELETE | `/api/v1/customers/{customerId}/payment-methods?expired=true` | Bulk delete expired unused cards | 200 |

### Merchants

| Method | Path | Purpose | Success |
|---|---|---|---|
| GET | `/api/v1/merchants?status=&page=&size=&sort=` | Summaries (interface projection) | 200 |
| POST | `/api/v1/merchants` | Create (`Create` validation group) | 201 |
| GET | `/api/v1/merchants/{id}` | Get one | 200 |
| PUT | `/api/v1/merchants/{id}` | Replace (`Update` validation group) | 200 |
| DELETE | `/api/v1/merchants/{id}` | Delete if no payments | 204 / 409 |
| GET | `/api/v1/merchants/code/{merchantCode}` | Find by code | 200 |
| GET | `/api/v1/merchants/active?country=` | `@NamedQuery` | 200 |
| GET | `/api/v1/merchants/{id}/daily-volume` | Native query | 200 |

### Payments

| Method | Path | Purpose | Success |
|---|---|---|---|
| POST | `/api/v1/payments` (header `Idempotency-Key`) | Create; replay returns 200 + `Idempotent-Replayed: true` | 201 |
| GET | `/api/v1/payments?status=&customerId=&merchantId=&currency=&minAmount=&maxAmount=&from=&to=` | Search (8 filters, fetch joins) | 200 |
| GET | `/api/v1/payments/{id}` | Get one (`If-None-Match` → 304) | 200 / 304 |
| HEAD | `/api/v1/payments/{id}` | Status and ETag in headers only | 200 |
| OPTIONS | `/api/v1/payments/{id}` | `Allow` + `X-Allowed-Actions` for the current status | 200 |
| PATCH | `/api/v1/payments/{id}` | Update description (`If-Match` **required**) | 200 / 412 / 428 |
| DELETE | `/api/v1/payments/{id}` | Delete an INITIATED payment | 204 / 409 |
| POST | `/api/v1/payments/{id}/authorize` | INITIATED → AUTHORIZED (or FAILED, 402) | 200 |
| POST | `/api/v1/payments/{id}/capture` | AUTHORIZED → CAPTURED (full or partial) | 200 |
| POST | `/api/v1/payments/{id}/cancel` | → CANCELLED | 200 |
| POST | `/api/v1/payments/{id}/settle` | CAPTURED → SETTLED | 200 |
| GET | `/api/v1/payments/{id}/transactions` | Ledger rows of a payment | 200 |
| GET | `/api/v1/payments/reference/{paymentRef}` | `@NamedQuery` with fetch joins | 200 |
| GET | `/api/v1/payments/count?status=` | `@NamedQuery` count | 200 |
| POST | `/api/v1/payments/settlements` | Settlement batch (bulk `UPDATE`) | 200 |
| POST | `/api/v1/payments/expirations?olderThanHours=` | Expire stale INITIATED (bulk `UPDATE`) | 200 |
| DELETE | `/api/v1/payments?olderThanDays=` | Purge old FAILED / CANCELLED (bulk `DELETE`) | 200 |

### Refunds (nested under a payment)

| Method | Path | Purpose | Success |
|---|---|---|---|
| POST | `/api/v1/payments/{paymentId}/refunds` (header `Idempotency-Key`) | Full or partial refund | 201 |
| GET | `/api/v1/payments/{paymentId}/refunds` | List | 200 |
| GET | `/api/v1/payments/{paymentId}/refunds/{refundId}` | Get one | 200 |

### Ledger and reports

| Method | Path | Purpose |
|---|---|---|
| GET | `/api/v1/transactions?type=&currency=&page=&size=&sort=` | Search the ledger |
| GET | `/api/v1/transactions/{id}` | One ledger row (read-only: `PUT` / `DELETE` give 405) |
| GET | `/api/v1/transactions/latest?limit=` | Native query with `LIMIT` |
| GET | `/api/v1/reports/payment-status` | Count and sum per status (`select new` + `GROUP BY`) |
| GET | `/api/v1/reports/merchant-revenue?from=&to=&minPayments=` | `GROUP BY` / `HAVING` |
| GET | `/api/v1/reports/top-spenders?minTotal=` | Join + `HAVING` |
| GET | `/api/v1/reports/refunds-by-merchant?minRefunds=` | Refund totals per merchant |
| GET | `/api/v1/reports/payments-above-merchant-average` | Correlated subquery |
| GET | `/api/v1/reports/merchant-balances` | Ledger balances (JPQL `CASE`) |

Also: Swagger UI `/swagger-ui.html`, OpenAPI `/v3/api-docs` and `/v3/api-docs.yaml`, health `/actuator/health`, info `/actuator/info`.

## Quick start

Requirements: **JDK 17 or later** and **Maven 3.9+**. Nothing else: the default database is in-memory H2.

```powershell
mvn spring-boot:run
```

or build and run the jar:

```powershell
mvn clean package
java -jar target/spring-boot-payment-management-1.0.0-SNAPSHOT.jar
```

Then open:

- Swagger UI: <http://localhost:8090/swagger-ui.html>
- OpenAPI JSON: <http://localhost:8090/v3/api-docs> (YAML: `/v3/api-docs.yaml`)
- H2 data is seeded by Flyway (`V2__seed_data.sql`): 4 customers, 3 merchants, 5 payment methods, 10 payments in every status, 3 refunds and 16 ledger rows.

The port is **8090** (8080 is often taken by Jenkins or another local tool). Change it with `SERVER_PORT=9000` or `--server.port=9000`.

## curl examples

On Windows use `curl.exe` from PowerShell (not the `curl` alias), or Git Bash.

```bash
# Create a payment (idempotent). Repeat the same call: 200 + Idempotent-Replayed: true, no second charge.
curl -i -X POST http://localhost:8090/api/v1/payments \
  -H "Content-Type: application/json" -H "Idempotency-Key: order-2026-12-0001" \
  -d '{"customerId":1,"merchantId":1,"paymentMethodId":1,"amount":1249.50,"currency":"INR","description":"Two paperbacks"}'

# Walk the lifecycle (use the id from the Location header)
curl -X POST http://localhost:8090/api/v1/payments/1001/authorize
curl -X POST http://localhost:8090/api/v1/payments/1001/capture -H "Content-Type: application/json" -d '{"amount":1000.00}'
curl -X POST http://localhost:8090/api/v1/payments/1001/refunds \
  -H "Content-Type: application/json" -H "Idempotency-Key: refund-2026-12-0001" -d '{"amount":200.00,"reason":"One book returned"}'
curl http://localhost:8090/api/v1/payments/1001/transactions

# Conditional requests
curl -i http://localhost:8090/api/v1/payments/2                                   # note the ETag: "0" for seed data
curl -i http://localhost:8090/api/v1/payments/2 -H 'If-None-Match: "0"'           # 304 Not Modified
curl -i -X PATCH http://localhost:8090/api/v1/payments/2 -H 'If-Match: "7"' \
  -H "Content-Type: application/json" -d '{"description":"stale"}'                # 412 Precondition Failed

# HEAD and OPTIONS
curl -I "http://localhost:8090/api/v1/customers?email=aarav.sharma@example.com"   # 200 or 404, no body
curl -i -X OPTIONS http://localhost:8090/api/v1/payments/4                        # Allow + X-Allowed-Actions

# Search with paging, filters and sorting
curl "http://localhost:8090/api/v1/payments?status=CAPTURED&currency=INR&minAmount=100&page=0&size=5&sort=amount,desc"

# Add a tokenised card (never a card number)
curl -X POST http://localhost:8090/api/v1/customers/4/payment-methods -H "Content-Type: application/json" \
  -d '{"type":"CARD","token":"tok_demo4242abcd","brand":"VISA","last4":"4242","expiryMonth":12,"expiryYear":2030,"holderName":"PRIYA NAIR","makeDefault":true}'

# Reports and bulk operations
curl "http://localhost:8090/api/v1/reports/merchant-revenue?from=2026-10-01T00:00:00Z&to=2027-01-01T00:00:00Z&minPayments=1"
curl -X POST http://localhost:8090/api/v1/payments/settlements
curl -X PATCH http://localhost:8090/api/v1/customers/status -H "Content-Type: application/json" -d '{"ids":[2],"status":"SUSPENDED"}'

# Correlation id: sent back in the response and printed in every log line of the request
curl -i http://localhost:8090/api/v1/merchants -H "X-Correlation-Id: demo-123"
```

On `authorize`, the simulated gateway declines amounts above `payment.gateway.max-amount` (50000.00 by default),
suspended customers, disabled payment methods and expired cards: the payment is saved as `FAILED` in its own
transaction (`REQUIRES_NEW`) and the request answers `402 Payment Required`.

## Errors

All errors are `application/problem+json` (RFC 9457):

```json
{
  "type": "urn:problem-type:invalid-payment-state",
  "title": "Invalid payment state",
  "status": 409,
  "detail": "Cannot capture a payment in status SETTLED; allowed next: []",
  "instance": "/api/v1/payments/1/capture",
  "timestamp": "2026-12-10T10:15:30Z",
  "correlationId": "5438c481-94d3-411a-9ceb-5f7310a9360e"
}
```

| Status | When |
|---|---|
| 400 | Validation errors (with an `errors` list), malformed JSON, bad sort / paging, missing Idempotency-Key |
| 402 | Payment declined by the (simulated) gateway |
| 404 | Resource not found |
| 405 | Method not allowed (e.g. `PUT` on the ledger) |
| 409 | Invalid state transition, duplicate, still referenced, concurrent modification, lock timeout |
| 412 | `If-Match` does not match the current version |
| 422 | Unknown referenced id, or an Idempotency-Key reused with a different body |
| 428 | `If-Match` required but missing |
| 500 | Unexpected error: details only in the server log; quote the `correlationId` |

## Database

- **H2 (default)**: in-memory `paymentdb`, created by Flyway from `db/migration/h2` + `db/migration/common`. `ddl-auto=validate`: Hibernate checks the entities against the schema but never changes it.
- **PostgreSQL (optional)**: profile `postgres`, `localhost:5432`, database `testdb`, user `testuser`, schema `payment_mgmt` (created by Flyway). The password is read only from the `DB_PASSWORD` environment variable and is never stored in the project:

  ```powershell
  $env:DB_PASSWORD = "<testuser app password>"
  # Optional: DB_URL and DB_USERNAME use these defaults
  # $env:DB_URL = "jdbc:postgresql://localhost:5432/testdb?currentSchema=payment_mgmt"
  # $env:DB_USERNAME = "testuser"
  mvn spring-boot:run "-Dspring-boot.run.profiles=postgres"
  ```

See [src/main/resources/db/migration/README.md](src/main/resources/db/migration/README.md) for the schema and seed data.

## Tests and coverage

```powershell
mvn verify
```

| Kind | Classes |
|---|---|
| Unit (JUnit 5 + Mockito) | `PaymentServiceTest`, `RefundServiceTest`, `CustomerMerchantServiceTest`, `SimulatedPaymentGatewayTest`, `PaymentTest`, `LogSanitizerTest`, `RequestValidationTest`, `ETagsTest`, `JpaConfigTest` |
| Web slice (`@WebMvcTest` + `@MockitoBean`) | `PaymentControllerTest`, `CustomerAndMerchantControllerTest` |
| JPA slice (`@DataJpaTest`, real JPQL on H2) | `PaymentRepositoryTest`, `OtherRepositoriesTest` |
| Integration (`@SpringBootTest(RANDOM_PORT)`, Failsafe) | `PaymentApiIT`: full lifecycle over HTTP, decline persisted, customer flows, reports, Swagger UI, and a check that `docs/openapi.yaml` is up to date |
| BDD API integration (Cucumber + RestAssured, Failsafe) | `PaymentApiCucumberIT`: idempotency, payment lifecycle, validation problems, and payment status reporting |

JaCoCo fails the build below **80 %** line coverage (currently about 94 % line / 84 % branch). The HTML report is in
`target/site/jacoco/index.html`.
The Cucumber HTML and JSON reports are generated at `target/cucumber.html` and `target/cucumber.json`.
Run only the Cucumber integration suite with `mvn "-Dit.test=PaymentApiCucumberIT" verify`.

If you change an endpoint, refresh the committed spec while the app runs:

```powershell
curl.exe -s http://localhost:8090/v3/api-docs.yaml -o docs/openapi.yaml
```

## Security scans (SAST / SCA / DAST)

| Tool | Kind | How |
|---|---|---|
| SpotBugs + FindSecBugs | SAST | `mvn -Psecurity verify` (fails on any finding; HTML, XML and SARIF) |
| PMD | SAST (quality) | `mvn -Psecurity verify` (report only) |
| OWASP Dependency-Check | SCA | `mvn -Psecurity verify` (HTML + JSON; reports every CVE, does not fail the build) |
| SonarQube | SAST + coverage + quality gate | `mvn -Psecurity verify sonar:sonar` (needs `SONAR_TOKEN`) |
| Gitleaks | Secrets | `gitleaks git .` / `gitleaks dir .` with [.gitleaks.toml](.gitleaks.toml) |
| OWASP ZAP | DAST | `zap-api-scan.py` in the `ghcr.io/zaproxy/zaproxy:stable` container, driven by `docs/openapi.yaml` |

Run everything at once and collect the reports in the git-ignored `security-reports/` folder:

```powershell
powershell -ExecutionPolicy Bypass -File security\run-security-scans.ps1 -SkipDependencyCheck
```

See [security/README.md](security/README.md) for prerequisites, options, the latest results and the justified exclusions.

## Build, versions and plugins

| | Version |
|---|---|
| Java (release) | 17 |
| Spring Boot | 3.5.16 (Tomcat, Jackson, PostgreSQL 42.7.15 and Log4j API pinned to patched versions) |
| springdoc-openapi | 2.8.13 |
| Flyway | managed by Spring Boot |
| JaCoCo | 0.8.16 |

Maven coordinates: `com.example:spring-boot-payment-management:1.0.0-SNAPSHOT`.

Plugins: `spring-boot-maven-plugin` (repackage + build-info), `maven-compiler-plugin`, `maven-surefire-plugin`,
`maven-failsafe-plugin`, `jacoco-maven-plugin` (80 % gate), `maven-javadoc-plugin` (doclint on: `mvn javadoc:javadoc`
builds with no warnings), `com.mycila:license-maven-plugin` (fails the build if a source file lacks the copyright
header), `org.codehaus.mojo:license-maven-plugin` (third-party licence report), and in the `security` profile
`spotbugs-maven-plugin`, `maven-pmd-plugin`, `dependency-check-maven` and `sonar-maven-plugin`.

Useful commands:

```powershell
mvn javadoc:javadoc                                     # API docs in target/reports/apidocs
mvn com.mycila:license-maven-plugin:5.1.2:format        # add the copyright header to new files
mvn org.codehaus.mojo:license-maven-plugin:2.4.0:add-third-party "-Dlicense.outputDirectory=." "-Dlicense.thirdPartyFilename=THIRD-PARTY-NOTICES.txt"
```

## License

Copyright 2026 Debajyoti Nath. Licensed under the [Apache License, Version 2.0](LICENSE). See [NOTICE](NOTICE) and
[THIRD-PARTY-NOTICES.txt](THIRD-PARTY-NOTICES.txt) for the licences of the bundled dependencies.
