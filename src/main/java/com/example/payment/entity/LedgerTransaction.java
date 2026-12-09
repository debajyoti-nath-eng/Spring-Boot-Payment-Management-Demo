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
import jakarta.persistence.EntityListeners;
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
import java.time.Instant;
import org.hibernate.annotations.Immutable;
import org.springframework.data.annotation.CreatedBy;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

/**
 * One entry of the <b>append-only ledger</b>: every money movement of a payment (authorization, capture,
 * void, refund, settlement) is recorded here and never changed afterwards.
 *
 * <p><b>Hibernate feature: {@code @Immutable}.</b> Hibernate never issues an UPDATE for this entity
 * (changes to a loaded instance are ignored), which is exactly what an audit ledger needs. There is no
 * {@code @Version} because rows are never updated; only the creation audit fields are used.</p>
 */
@Entity
@Immutable
@Table(name = "ledger_transaction")
@EntityListeners(AuditingEntityListener.class)
public class LedgerTransaction {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "ledger_transaction_seq")
    @SequenceGenerator(name = "ledger_transaction_seq", sequenceName = "ledger_transaction_seq", allocationSize = 50)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "payment_id", nullable = false)
    private Payment payment;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "refund_id")
    private Refund refund;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private TransactionType type;

    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal amount;

    @Column(nullable = false, length = 3)
    private String currency;

    @Column(length = 255)
    private String description;

    @CreatedDate
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @CreatedBy
    @Column(name = "created_by", length = 64, updatable = false)
    private String createdBy;

    /** Required by JPA; not for application code. */
    protected LedgerTransaction() {
        // required by JPA; application code uses the other constructor
    }

    /**
     * Creates a ledger entry in the payment's currency.
     *
     * @param payment     the payment the money movement belongs to
     * @param refund      the refund, for REFUND entries; otherwise {@code null}
     * @param type        what happened
     * @param amount      non-negative amount
     * @param description short human-readable text
     */
    public LedgerTransaction(Payment payment, Refund refund, TransactionType type, BigDecimal amount,
                             String description) {
        this.payment = payment;
        this.refund = refund;
        this.type = type;
        this.amount = amount.setScale(Payment.MONEY_SCALE, RoundingMode.HALF_EVEN);
        this.currency = payment.getCurrency();
        this.description = description;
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
     * Returns the payment (lazy proxy).
     *
     * @return the payment (lazy proxy)
     */
    public Payment getPayment() {
        return payment;
    }

    /**
     * Returns the refund for REFUND entries, otherwise {@code null}.
     *
     * @return the refund for REFUND entries, otherwise {@code null}
     */
    public Refund getRefund() {
        return refund;
    }

    /**
     * Returns transaction type.
     *
     * @return transaction type
     */
    public TransactionType getType() {
        return type;
    }

    /**
     * Returns amount (always non-negative).
     *
     * @return amount (always non-negative)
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
     * Returns description.
     *
     * @return description
     */
    public String getDescription() {
        return description;
    }

    /**
     * Returns creation time (UTC).
     *
     * @return creation time (UTC)
     */
    public Instant getCreatedAt() {
        return createdAt;
    }

    /**
     * Returns creating operator.
     *
     * @return creating operator
     */
    public String getCreatedBy() {
        return createdBy;
    }
}
