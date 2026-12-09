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

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.SequenceGenerator;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Locale;
import java.util.UUID;

/**
 * A full or partial refund of a captured {@link Payment}.
 *
 * <p>Like payments, refunds carry a unique {@code idempotencyKey} so a retried
 * {@code POST /payments/{id}/refunds} never refunds twice. The currency is always the payment's currency.</p>
 */
@Entity
@Table(name = "refund")
public class Refund extends AuditableEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "refund_seq")
    @SequenceGenerator(name = "refund_seq", sequenceName = "refund_seq", allocationSize = 50)
    private Long id;

    @Column(name = "refund_ref", nullable = false, length = 40, unique = true, updatable = false)
    private String refundRef;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "payment_id", nullable = false, updatable = false)
    private Payment payment;

    @Column(nullable = false, precision = 19, scale = 2, updatable = false)
    private BigDecimal amount;

    @Column(nullable = false, length = 3, updatable = false)
    private String currency;

    @Column(nullable = false, length = 255)
    private String reason;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private RefundStatus status = RefundStatus.PENDING;

    @Column(name = "idempotency_key", nullable = false, length = 64, unique = true, updatable = false)
    private String idempotencyKey;

    /** Required by JPA; not for application code. */
    protected Refund() {
        // required by JPA; application code uses the other constructor
    }

    /**
     * Creates a PENDING refund in the payment's currency.
     *
     * @param payment        refunded payment
     * @param amount         positive amount
     * @param reason         why the money is returned
     * @param idempotencyKey client-chosen key that makes the request safe to retry
     */
    public Refund(Payment payment, BigDecimal amount, String reason, String idempotencyKey) {
        this.refundRef = "RFD-" + UUID.randomUUID().toString().replace("-", "").toUpperCase(Locale.ROOT);
        this.payment = payment;
        this.amount = amount.setScale(Payment.MONEY_SCALE, RoundingMode.HALF_EVEN);
        this.currency = payment.getCurrency();
        this.reason = reason;
        this.idempotencyKey = idempotencyKey;
    }

    /** Marks the refund as COMPLETED. */
    public void complete() {
        this.status = RefundStatus.COMPLETED;
    }

    /**
     * Returns database id.
     *
     * @return database id
     */
    public Long getId() {
        return id;
    }

    /**
     * Returns public reference, e.g. {@code RFD-...}.
     *
     * @return public reference, e.g. {@code RFD-...}
     */
    public String getRefundRef() {
        return refundRef;
    }

    /**
     * Returns refunded payment (lazy proxy).
     *
     * @return refunded payment (lazy proxy)
     */
    public Payment getPayment() {
        return payment;
    }

    /**
     * Returns refunded amount.
     *
     * @return refunded amount
     */
    public BigDecimal getAmount() {
        return amount;
    }

    /**
     * Returns ISO-4217 currency code.
     *
     * @return ISO-4217 currency code
     */
    public String getCurrency() {
        return currency;
    }

    /**
     * Returns reason.
     *
     * @return reason
     */
    public String getReason() {
        return reason;
    }

    /**
     * Returns refund status.
     *
     * @return refund status
     */
    public RefundStatus getStatus() {
        return status;
    }

    /**
     * Returns the client's idempotency key.
     *
     * @return the client's idempotency key
     */
    public String getIdempotencyKey() {
        return idempotencyKey;
    }
}
