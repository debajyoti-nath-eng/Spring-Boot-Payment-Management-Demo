/*
 * Copyright 2026 Debajyoti Nath
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package com.example.payment.entity;

/**
 * Kind of {@link LedgerTransaction}.
 *
 * <p>Ledger amounts are always positive; the type says what happened. For a merchant's balance a
 * {@link #CAPTURE} adds money and a {@link #REFUND} removes it; the other types only record events.</p>
 */
public enum TransactionType {
    /** Funds reserved on the customer's payment method. */
    AUTHORIZATION,
    /** Reserved funds taken (fully or partly). */
    CAPTURE,
    /** An authorization released without capture (cancel). */
    VOID,
    /** Money returned to the customer. */
    REFUND,
    /** Captured money paid out to the merchant. */
    SETTLEMENT
}
