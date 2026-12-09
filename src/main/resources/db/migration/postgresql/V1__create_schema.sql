--
-- Copyright 2026 Debajyoti Nath
--
-- Licensed under the Apache License, Version 2.0 (the "License");
-- you may not use this file except in compliance with the License.
-- You may obtain a copy of the License at
--
--     http://www.apache.org/licenses/LICENSE-2.0
--
-- Unless required by applicable law or agreed to in writing, software
-- distributed under the License is distributed on an "AS IS" BASIS,
-- WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
-- See the License for the specific language governing permissions and
-- limitations under the License.
--

-- Payment Management schema. Flyway runs this once and records it in flyway_schema_history.
-- The H2 and PostgreSQL scripts are identical here; they live in separate {vendor} folders so either can
-- use vendor-specific syntax later without affecting the other.
--
-- Ids come from SEQUENCES (not IDENTITY columns) so Hibernate can batch INSERTs: with a sequence Hibernate
-- knows the id before the INSERT. INCREMENT BY 50 must equal the entity's allocationSize. Hibernate's
-- "pooled" optimizer treats each value as the top of a block of 50, so START WITH 1050 makes the first
-- generated id 1001, well clear of the hand-picked seed ids (< 1000).
--
-- Money: NUMERIC(19,2) + a 3-letter ISO-4217 currency column. Never FLOAT/DOUBLE for money.
-- Card data: only an opaque token from a (simulated) card vault, the brand and the last four digits.
-- There is deliberately no column that could hold a full card number (PAN) or a CVV.

CREATE SEQUENCE customer_seq           START WITH 1050 INCREMENT BY 50;
CREATE SEQUENCE merchant_seq           START WITH 1050 INCREMENT BY 50;
CREATE SEQUENCE payment_method_seq     START WITH 1050 INCREMENT BY 50;
CREATE SEQUENCE payment_seq            START WITH 1050 INCREMENT BY 50;
CREATE SEQUENCE refund_seq             START WITH 1050 INCREMENT BY 50;
CREATE SEQUENCE ledger_transaction_seq START WITH 1050 INCREMENT BY 50;

CREATE TABLE customer (
    id                 BIGINT        PRIMARY KEY,
    full_name          VARCHAR(120)  NOT NULL,
    email              VARCHAR(254)  NOT NULL,
    phone              VARCHAR(20),
    country_code       VARCHAR(2)    NOT NULL,
    status             VARCHAR(20)   NOT NULL,
    version            BIGINT        NOT NULL DEFAULT 0,
    created_at         TIMESTAMP(6) WITH TIME ZONE NOT NULL,
    updated_at         TIMESTAMP(6) WITH TIME ZONE NOT NULL,
    created_by         VARCHAR(64),
    last_modified_by   VARCHAR(64),
    CONSTRAINT uk_customer_email UNIQUE (email),
    CONSTRAINT ck_customer_status CHECK (status IN ('ACTIVE', 'SUSPENDED', 'CLOSED'))
);

CREATE TABLE merchant (
    id                  BIGINT        PRIMARY KEY,
    merchant_code       VARCHAR(20)   NOT NULL,
    name                VARCHAR(120)  NOT NULL,
    category_code       VARCHAR(4)    NOT NULL,
    country_code        VARCHAR(2)    NOT NULL,
    settlement_currency VARCHAR(3)    NOT NULL,
    fee_rate            NUMERIC(5,4)  NOT NULL,
    status              VARCHAR(20)   NOT NULL,
    version             BIGINT        NOT NULL DEFAULT 0,
    created_at          TIMESTAMP(6) WITH TIME ZONE NOT NULL,
    updated_at          TIMESTAMP(6) WITH TIME ZONE NOT NULL,
    created_by          VARCHAR(64),
    last_modified_by    VARCHAR(64),
    CONSTRAINT uk_merchant_code UNIQUE (merchant_code),
    CONSTRAINT ck_merchant_fee CHECK (fee_rate >= 0 AND fee_rate < 1),
    CONSTRAINT ck_merchant_status CHECK (status IN ('ACTIVE', 'SUSPENDED'))
);

CREATE TABLE payment_method (
    id                 BIGINT        PRIMARY KEY,
    customer_id        BIGINT        NOT NULL,
    type               VARCHAR(20)   NOT NULL,
    token              VARCHAR(80)   NOT NULL,
    brand              VARCHAR(20),
    last4              VARCHAR(4)    NOT NULL,
    expiry_month       INTEGER,
    expiry_year        INTEGER,
    holder_name        VARCHAR(120),
    is_default         BOOLEAN       NOT NULL,
    enabled            BOOLEAN       NOT NULL,
    version            BIGINT        NOT NULL DEFAULT 0,
    created_at         TIMESTAMP(6) WITH TIME ZONE NOT NULL,
    updated_at         TIMESTAMP(6) WITH TIME ZONE NOT NULL,
    created_by         VARCHAR(64),
    last_modified_by   VARCHAR(64),
    CONSTRAINT uk_payment_method_token UNIQUE (token),
    CONSTRAINT fk_payment_method_customer FOREIGN KEY (customer_id) REFERENCES customer (id),
    CONSTRAINT ck_payment_method_type CHECK (type IN ('CARD', 'BANK_ACCOUNT', 'WALLET')),
    CONSTRAINT ck_payment_method_month CHECK (expiry_month IS NULL OR expiry_month BETWEEN 1 AND 12)
);

CREATE TABLE payment (
    id                 BIGINT        PRIMARY KEY,
    payment_ref        VARCHAR(40)   NOT NULL,
    customer_id        BIGINT        NOT NULL,
    merchant_id        BIGINT        NOT NULL,
    payment_method_id  BIGINT        NOT NULL,
    amount             NUMERIC(19,2) NOT NULL,
    currency           VARCHAR(3)    NOT NULL,
    captured_amount    NUMERIC(19,2) NOT NULL DEFAULT 0,
    refunded_amount    NUMERIC(19,2) NOT NULL DEFAULT 0,
    status             VARCHAR(20)   NOT NULL,
    idempotency_key    VARCHAR(64)   NOT NULL,
    description        VARCHAR(255),
    failure_reason     VARCHAR(255),
    authorization_code VARCHAR(20),
    authorized_at      TIMESTAMP(6) WITH TIME ZONE,
    captured_at        TIMESTAMP(6) WITH TIME ZONE,
    settled_at         TIMESTAMP(6) WITH TIME ZONE,
    version            BIGINT        NOT NULL DEFAULT 0,
    created_at         TIMESTAMP(6) WITH TIME ZONE NOT NULL,
    updated_at         TIMESTAMP(6) WITH TIME ZONE NOT NULL,
    created_by         VARCHAR(64),
    last_modified_by   VARCHAR(64),
    CONSTRAINT uk_payment_ref UNIQUE (payment_ref),
    CONSTRAINT uk_payment_idempotency_key UNIQUE (idempotency_key),
    CONSTRAINT fk_payment_customer FOREIGN KEY (customer_id) REFERENCES customer (id),
    CONSTRAINT fk_payment_merchant FOREIGN KEY (merchant_id) REFERENCES merchant (id),
    CONSTRAINT fk_payment_method FOREIGN KEY (payment_method_id) REFERENCES payment_method (id),
    CONSTRAINT ck_payment_amount CHECK (amount > 0),
    CONSTRAINT ck_payment_captured CHECK (captured_amount >= 0 AND captured_amount <= amount),
    CONSTRAINT ck_payment_refunded CHECK (refunded_amount >= 0 AND refunded_amount <= captured_amount),
    CONSTRAINT ck_payment_status CHECK (status IN ('INITIATED', 'AUTHORIZED', 'CAPTURED', 'SETTLED', 'FAILED', 'CANCELLED'))
);

CREATE TABLE refund (
    id                 BIGINT        PRIMARY KEY,
    refund_ref         VARCHAR(40)   NOT NULL,
    payment_id         BIGINT        NOT NULL,
    amount             NUMERIC(19,2) NOT NULL,
    currency           VARCHAR(3)    NOT NULL,
    reason             VARCHAR(255)  NOT NULL,
    status             VARCHAR(20)   NOT NULL,
    idempotency_key    VARCHAR(64)   NOT NULL,
    version            BIGINT        NOT NULL DEFAULT 0,
    created_at         TIMESTAMP(6) WITH TIME ZONE NOT NULL,
    updated_at         TIMESTAMP(6) WITH TIME ZONE NOT NULL,
    created_by         VARCHAR(64),
    last_modified_by   VARCHAR(64),
    CONSTRAINT uk_refund_ref UNIQUE (refund_ref),
    CONSTRAINT uk_refund_idempotency_key UNIQUE (idempotency_key),
    CONSTRAINT fk_refund_payment FOREIGN KEY (payment_id) REFERENCES payment (id),
    CONSTRAINT ck_refund_amount CHECK (amount > 0),
    CONSTRAINT ck_refund_status CHECK (status IN ('PENDING', 'COMPLETED', 'FAILED'))
);

-- Append-only ledger: rows are only ever inserted (the entity is @Immutable), never updated.
CREATE TABLE ledger_transaction (
    id                 BIGINT        PRIMARY KEY,
    payment_id         BIGINT        NOT NULL,
    refund_id          BIGINT,
    type               VARCHAR(20)   NOT NULL,
    amount             NUMERIC(19,2) NOT NULL,
    currency           VARCHAR(3)    NOT NULL,
    description        VARCHAR(255),
    created_at         TIMESTAMP(6) WITH TIME ZONE NOT NULL,
    created_by         VARCHAR(64),
    CONSTRAINT fk_ledger_payment FOREIGN KEY (payment_id) REFERENCES payment (id),
    CONSTRAINT fk_ledger_refund FOREIGN KEY (refund_id) REFERENCES refund (id),
    CONSTRAINT ck_ledger_amount CHECK (amount >= 0),
    CONSTRAINT ck_ledger_type CHECK (type IN ('AUTHORIZATION', 'CAPTURE', 'VOID', 'REFUND', 'SETTLEMENT'))
);

CREATE INDEX ix_payment_method_customer ON payment_method (customer_id);
CREATE INDEX ix_payment_customer        ON payment (customer_id);
CREATE INDEX ix_payment_merchant        ON payment (merchant_id);
CREATE INDEX ix_payment_status_created  ON payment (status, created_at);
CREATE INDEX ix_refund_payment          ON refund (payment_id);
CREATE INDEX ix_ledger_payment          ON ledger_transaction (payment_id);
