# Database migrations (Flyway)

Flyway creates and fills the schema when the application starts. Hibernate never changes it
(`spring.jpa.hibernate.ddl-auto=validate` only checks that the entities match the tables).

```
db/migration/
├── h2/V1__create_schema.sql          DDL for H2 (the default, in-memory database)
├── postgresql/V1__create_schema.sql  DDL for PostgreSQL (profile "postgres", schema payment_mgmt)
└── common/V2__seed_data.sql          demo data, portable SQL, runs on both
```

`spring.flyway.locations` is `classpath:db/migration/{vendor},classpath:db/migration/common`. Spring Boot replaces
`{vendor}` with `h2` or `postgresql`, so each database gets its own DDL while the seed data is shared. The two DDL
files are kept identical on purpose; they are separate so that vendor-specific changes have a place to go.

## Rules for changing the schema

- **Never edit a migration that has already run** anywhere that matters. Flyway stores a checksum of every applied
  script and refuses to start if one changed. Add a new script instead: `V3__add_something.sql` (in `h2/` *and*
  `postgresql/`, or in `common/` if the SQL is portable).
- Keep the entity classes in `com.example.payment.entity` in step with the DDL; `validate` fails at start-up otherwise.

## Tables

| Table | Entity | Notes |
|---|---|---|
| `customer` | `Customer` | unique e-mail; status `ACTIVE` / `SUSPENDED` / `CLOSED` |
| `merchant` | `Merchant` | unique `merchant_code`; `fee_rate` between 0 and 1 |
| `payment_method` | `PaymentMethod` | unique vault `token`; only brand, `last4` and expiry, **never a card number** |
| `payment` | `Payment` | unique `payment_ref` and `idempotency_key`; CHECKs keep `0 <= refunded <= captured <= amount` |
| `refund` | `Refund` | unique `idempotency_key`; status `PENDING` / `COMPLETED` / `FAILED` |
| `ledger_transaction` | `LedgerTransaction` | append-only (`@Immutable` in JPA) |

Every table has `version` (optimistic locking) and the audit columns `created_at`, `updated_at`, `created_by`,
`updated_by`. Indexes cover the foreign keys and the `(status, created_at)` pair used by the settlement and expiry
batches.

## H2 and PostgreSQL differences in JPQL

Optional filters are written `(:param is null or column = :param)`. H2 accepts an untyped `null` parameter;
PostgreSQL does not when the parameter is only tested with `is null` or passed to a function such as `lower`
("could not determine data type of parameter", "function lower(bytea) does not exist"). Those parameters are
therefore cast in the query, e.g. `cast(:fromTime as Instant) is null` in `PaymentRepository.search` and
`cast(:text as String)` in `CustomerRepository.search`. Test with the `postgres` profile after changing a query.

## Sequences and ids

One sequence per table, `START WITH 1050 INCREMENT BY 50`. Hibernate's *pooled* optimizer reserves 50 ids per database
call, so the first row the API creates gets id **1001** and seed ids (1–10) never collide with generated ones.

## Seed data (`V2__seed_data.sql`)

| Data | What it is for |
|---|---|
| 4 customers | customer 3 is `SUSPENDED` (payments are declined); customer 4 has no payments (`/customers/without-payments`) |
| 3 merchants | `MER-TRAVEL3` is `SUSPENDED` |
| 5 payment methods | tokens only (`tok_demo...`); method 4 is an expired card, method 5 a disabled bank account |
| 10 payments | one or more in every status: `INITIATED`, `AUTHORIZED`, `CAPTURED` (incl. partly and fully refunded), `SETTLED` (INR and USD), `FAILED`, `CANCELLED` |
| 3 refunds | two `COMPLETED`, one `FAILED` |
| 16 ledger rows | the money movements of the payments above |

All names and e-mail addresses are made up (`@example.com`).
