# Business Document

## Purpose

This application demonstrates the core domain and operational rules of a payment-management API. It is a local
proof of concept, not a payment processor. The gateway is simulated, and no real payment instrument or network
transaction is accepted.

## Core entities

| Entity | Business role |
|---|---|
| Customer | Owns payment methods and initiates payments |
| Merchant | Receives payment volume and has an active/suspended/closed status |
| PaymentMethod | A tokenised card or bank account reference containing only safe display fields |
| Payment | One authorization/capture/settlement attempt for a customer and merchant |
| Refund | A partial or full return of captured money |
| LedgerTransaction | An append-only money-movement record |

## Protected payment data

Card and bank data must be represented by vault tokens such as `tok_...`. The API stores the brand and last four
digits, validates expiry information, and does not store or log a PAN. Log sanitization masks PAN-like values.

## Payment lifecycle

```text
INITIATED --authorize--> AUTHORIZED --capture--> CAPTURED --settle--> SETTLED
    |                        |
    |                        +--cancel--> CANCELLED
    +--cancel / expire--> CANCELLED
    |
    +--decline--> FAILED
```

Allowed transitions are centralized in `PaymentStatus`. Invalid transitions are rejected with HTTP 409 and an
RFC 9457 problem response.

### State rules

- **Initiated:** can be authorized, cancelled or expired.
- **Authorized:** can be captured or cancelled (void).
- **Captured:** can be settled or partially/full refunded.
- **Settled:** remains settled; money can only leave through a refund.
- **Failed:** a terminal authorization failure; old rows can be purged by the API.
- **Cancelled:** a terminal non-captured state; old rows can be purged by the API.

## Authorization and capture

Creation records an `INITIATED` payment. Authorization delegates to the simulated gateway. Amounts above the
configured gateway maximum are declined. A successful authorization changes the state to `AUTHORIZED`; a decline
changes it to `FAILED` while preserving a recorded failure context.

Capture requires a payment in `AUTHORIZED` state. It may capture the full amount or a partial amount:

- the captured amount cannot exceed the authorized amount;
- the captured amount must remain consistent with the configured currency and scale;
- capture writes a ledger transaction in the same database transaction.

Settlement moves a captured payment to `SETTLED` after the configured settlement delay. A batch settles eligible
captured payments and reports operation counts.

## Refund rules

A refund is available only for a captured or settled payment with captured funds remaining. The refund amount
must be positive and cannot exceed the unrefunded captured amount. Partial refunds can be repeated; a refund that
reaches the captured amount is the full refund.

Refund processing uses repeatable-read isolation and writes a completed refund plus a ledger transaction. The
operation is idempotent so a repeated key never performs a second refund.

## Ledger

Every money movement creates an append-only `LedgerTransaction`:

- authorization;
- capture;
- authorization void/cancel;
- refund;
- settlement.

Ledger writes belong to the same transaction as the corresponding payment/refund state change. The ledger is not
a user-editable resource. Report balances are derived from transaction types and currencies.

## Idempotency

Payment and refund creation require `Idempotency-Key`. The key is unique per operation and is stored with the
original request identity:

- the same key and request returns the original result;
- the same key with a different body is rejected with HTTP 422;
- replay does not create duplicate money movements.

## Concurrency and HTTP validation

Mutable resources expose a JPA version as an HTTP `ETag`. Updates may require `If-Match`; mismatches produce HTTP
412. A read with `If-None-Match` can return HTTP 304. Missing required preconditions produce HTTP 428.

Pessimistic locking protects selected state transitions against concurrent database updates. Optimistic locking
detects stale resource edits.

## Customer and merchant rules

- Customer e-mail addresses are unique.
- Customers cannot be deleted while they have payments.
- Merchants cannot be deleted while they have payments.
- Merchant codes and payment references are unique.
- Payment methods can be activated/deactivated, set as default or deleted only when unused.
- Merchants and customers can have suspended/closed states that prevent inappropriate operations.

## Reporting

The API provides:

- payment counts and totals by status;
- merchant revenue with optional minimum-payment thresholds;
- top-spending customers;
- refund totals by merchant;
- payments above a merchant's average;
- merchant ledger balances;
- merchant daily volume;
- recent ledger transactions.

Reports are derived views and do not modify balances or payment state.
