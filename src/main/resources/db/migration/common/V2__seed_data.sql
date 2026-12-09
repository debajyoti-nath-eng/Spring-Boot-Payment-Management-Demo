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

-- Portable seed data (H2 and PostgreSQL) so every endpoint and report has something to show.
-- All people, e-mail addresses (example.com), merchants and tokens are fictional.
-- Payment methods hold only a vault token, brand and last four digits; there is no card number anywhere.

INSERT INTO customer (id, full_name, email, phone, country_code, status, version, created_at, updated_at, created_by, last_modified_by) VALUES
 (1, 'Aarav Sharma',  'aarav.sharma@example.com',  '+919800000001', 'IN', 'ACTIVE',    0, TIMESTAMP WITH TIME ZONE '2026-10-01 09:00:00+00', TIMESTAMP WITH TIME ZONE '2026-10-01 09:00:00+00', 'seed', 'seed'),
 (2, 'Emma Johnson',  'emma.johnson@example.com',  '+447700900002', 'GB', 'ACTIVE',    0, TIMESTAMP WITH TIME ZONE '2026-10-02 09:00:00+00', TIMESTAMP WITH TIME ZONE '2026-10-02 09:00:00+00', 'seed', 'seed'),
 (3, 'Lucas Weber',   'lucas.weber@example.com',   '+491510000003', 'DE', 'SUSPENDED', 0, TIMESTAMP WITH TIME ZONE '2026-10-03 09:00:00+00', TIMESTAMP WITH TIME ZONE '2026-10-03 09:00:00+00', 'seed', 'seed'),
 (4, 'Priya Patel',   'priya.patel@example.com',   NULL,            'IN', 'ACTIVE',    0, TIMESTAMP WITH TIME ZONE '2026-10-04 09:00:00+00', TIMESTAMP WITH TIME ZONE '2026-10-04 09:00:00+00', 'seed', 'seed');

INSERT INTO merchant (id, merchant_code, name, category_code, country_code, settlement_currency, fee_rate, status, version, created_at, updated_at, created_by, last_modified_by) VALUES
 (1, 'MER-BOOKS01', 'Paper Trail Books', '5942', 'IN', 'INR', 0.0200, 'ACTIVE',    0, TIMESTAMP WITH TIME ZONE '2026-10-01 08:00:00+00', TIMESTAMP WITH TIME ZONE '2026-10-01 08:00:00+00', 'seed', 'seed'),
 (2, 'MER-CAFE002', 'Bean There Cafe',   '5814', 'GB', 'GBP', 0.0150, 'ACTIVE',    0, TIMESTAMP WITH TIME ZONE '2026-10-01 08:00:00+00', TIMESTAMP WITH TIME ZONE '2026-10-01 08:00:00+00', 'seed', 'seed'),
 (3, 'MER-TRAVEL3', 'Skyline Travel',    '4722', 'US', 'USD', 0.0250, 'SUSPENDED', 0, TIMESTAMP WITH TIME ZONE '2026-10-01 08:00:00+00', TIMESTAMP WITH TIME ZONE '2026-10-01 08:00:00+00', 'seed', 'seed');

INSERT INTO payment_method (id, customer_id, type, token, brand, last4, expiry_month, expiry_year, holder_name, is_default, enabled, version, created_at, updated_at, created_by, last_modified_by) VALUES
 (1, 1, 'CARD',         'tok_demoA1b2C3d4E5f6G7h8', 'VISA',       '4242', 12,   2029, 'AARAV SHARMA', TRUE,  TRUE,  0, TIMESTAMP WITH TIME ZONE '2026-10-01 09:05:00+00', TIMESTAMP WITH TIME ZONE '2026-10-01 09:05:00+00', 'seed', 'seed'),
 (2, 1, 'WALLET',       'tok_demoW4ll3tX9y8Z7w6v5', NULL,         '9876', NULL, NULL, NULL,           FALSE, TRUE,  0, TIMESTAMP WITH TIME ZONE '2026-10-01 09:06:00+00', TIMESTAMP WITH TIME ZONE '2026-10-01 09:06:00+00', 'seed', 'seed'),
 (3, 2, 'CARD',         'tok_demoM4st3rC4rd0001aa', 'MASTERCARD', '4444', 8,    2028, 'EMMA JOHNSON', TRUE,  TRUE,  0, TIMESTAMP WITH TIME ZONE '2026-10-02 09:05:00+00', TIMESTAMP WITH TIME ZONE '2026-10-02 09:05:00+00', 'seed', 'seed'),
 (4, 3, 'CARD',         'tok_demoAm3xExp1r3d0001b', 'AMEX',       '0005', 1,    2025, 'LUCAS WEBER',  TRUE,  TRUE,  0, TIMESTAMP WITH TIME ZONE '2026-10-03 09:05:00+00', TIMESTAMP WITH TIME ZONE '2026-10-03 09:05:00+00', 'seed', 'seed'),
 (5, 2, 'BANK_ACCOUNT', 'tok_demoB4nkAcc0unt0001c', NULL,         '6789', NULL, NULL, 'EMMA JOHNSON', FALSE, FALSE, 0, TIMESTAMP WITH TIME ZONE '2026-10-02 09:06:00+00', TIMESTAMP WITH TIME ZONE '2026-10-02 09:06:00+00', 'seed', 'seed');

INSERT INTO payment (id, payment_ref, customer_id, merchant_id, payment_method_id, amount, currency, captured_amount, refunded_amount, status, idempotency_key, description, failure_reason, authorization_code, authorized_at, captured_at, settled_at, version, created_at, updated_at, created_by, last_modified_by) VALUES
 (1,  'PAY-SEED-0001', 1, 1, 1, 1500.00, 'INR', 1500.00, 500.00, 'SETTLED',   'seed-key-0001', 'Three novels',          NULL,                 'A10001', TIMESTAMP WITH TIME ZONE '2026-11-02 10:00:01+00', TIMESTAMP WITH TIME ZONE '2026-11-02 10:05:00+00', TIMESTAMP WITH TIME ZONE '2026-11-03 00:00:00+00', 0, TIMESTAMP WITH TIME ZONE '2026-11-02 10:00:00+00', TIMESTAMP WITH TIME ZONE '2026-11-04 12:00:00+00', 'seed', 'seed'),
 (2,  'PAY-SEED-0002', 1, 1, 1, 2500.00, 'INR', 2500.00, 0.00,   'CAPTURED',  'seed-key-0002', 'Textbook bundle',       NULL,                 'A10002', TIMESTAMP WITH TIME ZONE '2026-11-05 11:00:01+00', TIMESTAMP WITH TIME ZONE '2026-11-05 11:02:00+00', NULL, 0, TIMESTAMP WITH TIME ZONE '2026-11-05 11:00:00+00', TIMESTAMP WITH TIME ZONE '2026-11-05 11:02:00+00', 'seed', 'seed'),
 (3,  'PAY-SEED-0003', 2, 2, 3, 12.50,   'GBP', 12.50,   12.50,  'CAPTURED',  'seed-key-0003', 'Breakfast',             NULL,                 'A10003', TIMESTAMP WITH TIME ZONE '2026-11-06 08:00:01+00', TIMESTAMP WITH TIME ZONE '2026-11-06 08:00:30+00', NULL, 0, TIMESTAMP WITH TIME ZONE '2026-11-06 08:00:00+00', TIMESTAMP WITH TIME ZONE '2026-11-06 09:00:00+00', 'seed', 'seed'),
 (4,  'PAY-SEED-0004', 2, 2, 3, 8.75,    'GBP', 0.00,    0.00,   'AUTHORIZED','seed-key-0004', 'Coffee and cake',       NULL,                 'A10004', TIMESTAMP WITH TIME ZONE '2026-11-07 08:30:01+00', NULL, NULL, 0, TIMESTAMP WITH TIME ZONE '2026-11-07 08:30:00+00', TIMESTAMP WITH TIME ZONE '2026-11-07 08:30:01+00', 'seed', 'seed'),
 (5,  'PAY-SEED-0005', 1, 1, 2, 999.00,  'INR', 0.00,    0.00,   'INITIATED', 'seed-key-0005', 'Gift card',             NULL,                 NULL,     NULL, NULL, NULL, 0, TIMESTAMP WITH TIME ZONE '2026-11-08 15:00:00+00', TIMESTAMP WITH TIME ZONE '2026-11-08 15:00:00+00', 'seed', 'seed'),
 (6,  'PAY-SEED-0006', 2, 2, 3, 45.00,   'GBP', 0.00,    0.00,   'FAILED',    'seed-key-0006', 'Catering order',        'Insufficient funds', NULL,     NULL, NULL, NULL, 0, TIMESTAMP WITH TIME ZONE '2026-11-09 12:00:00+00', TIMESTAMP WITH TIME ZONE '2026-11-09 12:00:02+00', 'seed', 'seed'),
 (7,  'PAY-SEED-0007', 1, 1, 1, 300.00,  'INR', 0.00,    0.00,   'CANCELLED', 'seed-key-0007', 'Magazine subscription', NULL,                 NULL,     NULL, NULL, NULL, 0, TIMESTAMP WITH TIME ZONE '2026-11-10 10:00:00+00', TIMESTAMP WITH TIME ZONE '2026-11-10 10:10:00+00', 'seed', 'seed'),
 (8,  'PAY-SEED-0008', 3, 3, 4, 820.00,  'USD', 820.00,  0.00,   'SETTLED',   'seed-key-0008', 'Flight booking',        NULL,                 'A10008', TIMESTAMP WITH TIME ZONE '2026-10-20 18:00:01+00', TIMESTAMP WITH TIME ZONE '2026-10-20 18:01:00+00', TIMESTAMP WITH TIME ZONE '2026-10-21 00:00:00+00', 0, TIMESTAMP WITH TIME ZONE '2026-10-20 18:00:00+00', TIMESTAMP WITH TIME ZONE '2026-10-21 00:00:00+00', 'seed', 'seed'),
 (9,  'PAY-SEED-0009', 2, 2, 3, 30.00,   'GBP', 20.00,   0.00,   'CAPTURED',  'seed-key-0009', 'Lunch (partial)',       NULL,                 'A10009', TIMESTAMP WITH TIME ZONE '2026-11-11 12:30:01+00', TIMESTAMP WITH TIME ZONE '2026-11-11 13:30:00+00', NULL, 0, TIMESTAMP WITH TIME ZONE '2026-11-11 12:30:00+00', TIMESTAMP WITH TIME ZONE '2026-11-11 13:30:00+00', 'seed', 'seed'),
 (10, 'PAY-SEED-0010', 1, 1, 1, 4800.00, 'INR', 0.00,    0.00,   'AUTHORIZED','seed-key-0010', 'Encyclopaedia set',     NULL,                 'A10010', TIMESTAMP WITH TIME ZONE '2026-11-12 09:00:01+00', NULL, NULL, 0, TIMESTAMP WITH TIME ZONE '2026-11-12 09:00:00+00', TIMESTAMP WITH TIME ZONE '2026-11-12 09:00:01+00', 'seed', 'seed');

INSERT INTO refund (id, refund_ref, payment_id, amount, currency, reason, status, idempotency_key, version, created_at, updated_at, created_by, last_modified_by) VALUES
 (1, 'RFD-SEED-0001', 1, 500.00, 'INR', 'One book arrived damaged',    'COMPLETED', 'seed-refund-key-0001', 0, TIMESTAMP WITH TIME ZONE '2026-11-04 12:00:00+00', TIMESTAMP WITH TIME ZONE '2026-11-04 12:00:00+00', 'seed', 'seed'),
 (2, 'RFD-SEED-0002', 3, 12.50,  'GBP', 'Order cancelled by customer', 'COMPLETED', 'seed-refund-key-0002', 0, TIMESTAMP WITH TIME ZONE '2026-11-06 09:00:00+00', TIMESTAMP WITH TIME ZONE '2026-11-06 09:00:00+00', 'seed', 'seed'),
 (3, 'RFD-SEED-0003', 2, 100.00, 'INR', 'Duplicate charge (rejected)', 'FAILED',    'seed-refund-key-0003', 0, TIMESTAMP WITH TIME ZONE '2026-11-05 12:00:00+00', TIMESTAMP WITH TIME ZONE '2026-11-05 12:00:00+00', 'seed', 'seed');

INSERT INTO ledger_transaction (id, payment_id, refund_id, type, amount, currency, description, created_at, created_by) VALUES
 (1,  1,  NULL, 'AUTHORIZATION', 1500.00, 'INR', 'Authorization A10001', TIMESTAMP WITH TIME ZONE '2026-11-02 10:00:01+00', 'seed'),
 (2,  1,  NULL, 'CAPTURE',       1500.00, 'INR', 'Capture',              TIMESTAMP WITH TIME ZONE '2026-11-02 10:05:00+00', 'seed'),
 (3,  1,  NULL, 'SETTLEMENT',    1500.00, 'INR', 'Daily settlement',     TIMESTAMP WITH TIME ZONE '2026-11-03 00:00:00+00', 'seed'),
 (4,  1,  1,    'REFUND',        500.00,  'INR', 'Refund RFD-SEED-0001', TIMESTAMP WITH TIME ZONE '2026-11-04 12:00:00+00', 'seed'),
 (5,  2,  NULL, 'AUTHORIZATION', 2500.00, 'INR', 'Authorization A10002', TIMESTAMP WITH TIME ZONE '2026-11-05 11:00:01+00', 'seed'),
 (6,  2,  NULL, 'CAPTURE',       2500.00, 'INR', 'Capture',              TIMESTAMP WITH TIME ZONE '2026-11-05 11:02:00+00', 'seed'),
 (7,  3,  NULL, 'AUTHORIZATION', 12.50,   'GBP', 'Authorization A10003', TIMESTAMP WITH TIME ZONE '2026-11-06 08:00:01+00', 'seed'),
 (8,  3,  NULL, 'CAPTURE',       12.50,   'GBP', 'Capture',              TIMESTAMP WITH TIME ZONE '2026-11-06 08:00:30+00', 'seed'),
 (9,  3,  2,    'REFUND',        12.50,   'GBP', 'Refund RFD-SEED-0002', TIMESTAMP WITH TIME ZONE '2026-11-06 09:00:00+00', 'seed'),
 (10, 4,  NULL, 'AUTHORIZATION', 8.75,    'GBP', 'Authorization A10004', TIMESTAMP WITH TIME ZONE '2026-11-07 08:30:01+00', 'seed'),
 (11, 8,  NULL, 'AUTHORIZATION', 820.00,  'USD', 'Authorization A10008', TIMESTAMP WITH TIME ZONE '2026-10-20 18:00:01+00', 'seed'),
 (12, 8,  NULL, 'CAPTURE',       820.00,  'USD', 'Capture',              TIMESTAMP WITH TIME ZONE '2026-10-20 18:01:00+00', 'seed'),
 (13, 8,  NULL, 'SETTLEMENT',    820.00,  'USD', 'Daily settlement',     TIMESTAMP WITH TIME ZONE '2026-10-21 00:00:00+00', 'seed'),
 (14, 9,  NULL, 'AUTHORIZATION', 30.00,   'GBP', 'Authorization A10009', TIMESTAMP WITH TIME ZONE '2026-11-11 12:30:01+00', 'seed'),
 (15, 9,  NULL, 'CAPTURE',       20.00,   'GBP', 'Partial capture',      TIMESTAMP WITH TIME ZONE '2026-11-11 13:30:00+00', 'seed'),
 (16, 10, NULL, 'AUTHORIZATION', 4800.00, 'INR', 'Authorization A10010', TIMESTAMP WITH TIME ZONE '2026-11-12 09:00:01+00', 'seed');
