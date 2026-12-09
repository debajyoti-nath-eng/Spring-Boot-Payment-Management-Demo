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

import java.util.Collections;
import java.util.EnumSet;
import java.util.Set;

/**
 * Status of a {@link Payment}, with its allowed transitions (a small <b>state machine</b>).
 *
 * <pre>
 *   INITIATED ──authorize──▶ AUTHORIZED ──capture──▶ CAPTURED ──settle──▶ SETTLED
 *       │                        │
 *       ├──cancel──▶ CANCELLED ◀─┤ (cancel = void the authorization)
 *       └──decline─▶ FAILED ◀────┘
 * </pre>
 *
 * <p>Refunds do not change the status: they increase {@code Payment.refundedAmount} of a CAPTURED or
 * SETTLED payment. {@link #canTransitionTo(PaymentStatus)} is the single place that knows the rules, so the
 * service, the {@code OPTIONS} endpoint and the tests all agree.</p>
 */
public enum PaymentStatus {
    /** Created; nothing reserved yet. */
    INITIATED,
    /** Funds reserved on the customer's payment method. */
    AUTHORIZED,
    /** Funds taken; may be refunded. */
    CAPTURED,
    /** Paid out to the merchant (final, may still be refunded). */
    SETTLED,
    /** Declined or expired (final). */
    FAILED,
    /** Cancelled before capture (final). */
    CANCELLED;

    /**
     * Statuses this status may move to.
     *
     * @return an unmodifiable set, empty for final statuses
     */
    public Set<PaymentStatus> allowedTransitions() {
        return switch (this) {
            case INITIATED -> Collections.unmodifiableSet(EnumSet.of(AUTHORIZED, FAILED, CANCELLED));
            case AUTHORIZED -> Collections.unmodifiableSet(EnumSet.of(CAPTURED, FAILED, CANCELLED));
            case CAPTURED -> Collections.unmodifiableSet(EnumSet.of(SETTLED));
            case SETTLED, FAILED, CANCELLED -> Collections.emptySet();
        };
    }

    /**
     * Checks one transition.
     *
     * @param next the desired status
     * @return {@code true} if {@code this -> next} is allowed
     */
    public boolean canTransitionTo(PaymentStatus next) {
        return allowedTransitions().contains(next);
    }

    /**
     * Whether refunds may be issued in this status.
     *
     * @return {@code true} for CAPTURED and SETTLED
     */
    public boolean isRefundable() {
        return this == CAPTURED || this == SETTLED;
    }
}
