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

import com.example.payment.exception.InvalidPaymentStateException;
import jakarta.persistence.CascadeType;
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
import jakarta.persistence.NamedQueries;
import jakarta.persistence.NamedQuery;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.SequenceGenerator;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * A payment from a {@link Customer} to a {@link Merchant} using one of the customer's
 * {@link PaymentMethod}s. The aggregate root of the payment domain.
 *
 * <p><b>Money:</b> {@link BigDecimal} amounts (never {@code double}) with an ISO-4217 currency code.
 * {@code capturedAmount} may be lower than {@code amount} (partial capture) and {@code refundedAmount}
 * never exceeds {@code capturedAmount}; database CHECK constraints enforce the same rules.</p>
 *
 * <p><b>Idempotency:</b> {@code idempotencyKey} is unique. A client that retries {@code POST /payments}
 * with the same {@code Idempotency-Key} header gets the original payment back instead of paying twice.</p>
 *
 * <p><b>State machine:</b> the business methods ({@link #authorize}, {@link #capture}, {@link #cancel},
 * {@link #fail}, {@link #settle}, {@link #registerRefund}) check {@link PaymentStatus#canTransitionTo}
 * before changing anything, so an illegal transition can never be persisted.</p>
 *
 * <p><b>JPA features:</b> three LAZY {@code @ManyToOne} associations; {@code @OneToMany} to refunds and
 * ledger transactions; two {@code @NamedQuery}s used by {@code PaymentRepository}.</p>
 */
@Entity
@Table(name = "payment")
@NamedQueries({
    @NamedQuery(name = "Payment.findByPaymentRef",
            query = "select p from Payment p join fetch p.customer join fetch p.merchant join fetch p.paymentMethod"
                    + " where p.paymentRef = :paymentRef"),
    @NamedQuery(name = "Payment.countByStatus",
            query = "select count(p) from Payment p where p.status = :status")
})
public class Payment extends AuditableEntity {

    /** Monetary scale: amounts are stored with exactly two decimals. */
    public static final int MONEY_SCALE = 2;

    private static final BigDecimal ZERO = BigDecimal.ZERO.setScale(MONEY_SCALE);

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "payment_seq")
    @SequenceGenerator(name = "payment_seq", sequenceName = "payment_seq", allocationSize = 50)
    private Long id;

    @Column(name = "payment_ref", nullable = false, length = 40, unique = true, updatable = false)
    private String paymentRef;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "customer_id", nullable = false, updatable = false)
    private Customer customer;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "merchant_id", nullable = false, updatable = false)
    private Merchant merchant;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "payment_method_id", nullable = false, updatable = false)
    private PaymentMethod paymentMethod;

    @Column(nullable = false, precision = 19, scale = 2, updatable = false)
    private BigDecimal amount;

    @Column(nullable = false, length = 3, updatable = false)
    private String currency;

    @Column(name = "captured_amount", nullable = false, precision = 19, scale = 2)
    private BigDecimal capturedAmount = ZERO;

    @Column(name = "refunded_amount", nullable = false, precision = 19, scale = 2)
    private BigDecimal refundedAmount = ZERO;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private PaymentStatus status = PaymentStatus.INITIATED;

    @Column(name = "idempotency_key", nullable = false, length = 64, unique = true, updatable = false)
    private String idempotencyKey;

    @Column(length = 255)
    private String description;

    @Column(name = "failure_reason", length = 255)
    private String failureReason;

    @Column(name = "authorization_code", length = 20)
    private String authorizationCode;

    @Column(name = "authorized_at")
    private Instant authorizedAt;

    @Column(name = "captured_at")
    private Instant capturedAt;

    @Column(name = "settled_at")
    private Instant settledAt;

    @OneToMany(mappedBy = "payment", cascade = CascadeType.ALL)
    @OrderBy("id ASC")
    private List<Refund> refunds = new ArrayList<>();

    /** Required by JPA; not for application code. */
    protected Payment() {
        // required by JPA; application code uses the other constructor
    }

    /**
     * Creates an INITIATED payment with a fresh public reference ({@code PAY-} + 32 hex characters).
     *
     * @param customer       paying customer
     * @param merchant       receiving merchant
     * @param paymentMethod  one of the customer's payment methods
     * @param amount         positive amount with at most 2 decimals
     * @param currency       ISO-4217 code
     * @param idempotencyKey client-chosen key that makes the create request safe to retry
     * @param description    optional free text
     */
    public Payment(Customer customer, Merchant merchant, PaymentMethod paymentMethod, BigDecimal amount,
                   String currency, String idempotencyKey, String description) {
        this.paymentRef = "PAY-" + UUID.randomUUID().toString().replace("-", "").toUpperCase(Locale.ROOT);
        this.customer = customer;
        this.merchant = merchant;
        this.paymentMethod = paymentMethod;
        this.amount = amount.setScale(MONEY_SCALE, RoundingMode.HALF_EVEN);   // validation allows at most 2 decimals
        this.currency = currency.toUpperCase(Locale.ROOT);
        this.idempotencyKey = idempotencyKey;
        this.description = description;
    }

    /**
     * INITIATED to AUTHORIZED: the card network reserved the funds.
     *
     * @param code authorization code from the network
     * @param now  current time
     */
    public void authorize(String code, Instant now) {
        moveTo(PaymentStatus.AUTHORIZED, "authorize");
        this.authorizationCode = code;
        this.authorizedAt = now;
    }

    /**
     * AUTHORIZED to CAPTURED, fully or partly.
     *
     * @param captureAmount amount to take; {@code null} means the full authorized amount
     * @param now           current time
     * @return the amount actually captured
     */
    public BigDecimal capture(BigDecimal captureAmount, Instant now) {
        BigDecimal toCapture = captureAmount == null ? amount : captureAmount.setScale(MONEY_SCALE, RoundingMode.HALF_EVEN);
        if (toCapture.compareTo(amount) > 0) {
            throw new InvalidPaymentStateException(
                    "Capture amount " + toCapture + " exceeds the authorized amount " + amount);
        }
        moveTo(PaymentStatus.CAPTURED, "capture");
        this.capturedAmount = toCapture;
        this.capturedAt = now;
        return toCapture;
    }

    /**
     * INITIATED or AUTHORIZED to CANCELLED.
     *
     * @param reason optional reason, stored in {@code failureReason}
     * @return {@code true} if an authorization was voided (a VOID ledger entry is needed)
     */
    public boolean cancel(String reason) {
        boolean wasAuthorized = status == PaymentStatus.AUTHORIZED;
        moveTo(PaymentStatus.CANCELLED, "cancel");
        this.failureReason = reason;
        return wasAuthorized;
    }

    /**
     * INITIATED or AUTHORIZED to FAILED (declined or expired).
     *
     * @param reason why it failed
     */
    public void fail(String reason) {
        moveTo(PaymentStatus.FAILED, "fail");
        this.failureReason = reason;
    }

    /**
     * CAPTURED to SETTLED: paid out to the merchant.
     *
     * @param now current time
     */
    public void settle(Instant now) {
        moveTo(PaymentStatus.SETTLED, "settle");
        this.settledAt = now;
    }

    /**
     * Records a completed refund. Only CAPTURED or SETTLED payments can be refunded, and never more than
     * was captured.
     *
     * @param refundAmount positive amount
     */
    public void registerRefund(BigDecimal refundAmount) {
        if (!status.isRefundable()) {
            throw new InvalidPaymentStateException("A " + status + " payment cannot be refunded");
        }
        if (refundAmount.compareTo(getRefundableAmount()) > 0) {
            throw new InvalidPaymentStateException("Refund amount " + refundAmount
                    + " exceeds the refundable amount " + getRefundableAmount());
        }
        this.refundedAmount = refundedAmount.add(refundAmount).setScale(MONEY_SCALE, RoundingMode.HALF_EVEN);
    }

    /**
     * How much can still be refunded.
     *
     * @return captured minus refunded amount
     */
    public BigDecimal getRefundableAmount() {
        return capturedAmount.subtract(refundedAmount);
    }

    private void moveTo(PaymentStatus next, String action) {
        if (!status.canTransitionTo(next)) {
            throw new InvalidPaymentStateException(
                    "Cannot " + action + " a payment in status " + status + "; allowed next: " + status.allowedTransitions());
        }
        this.status = next;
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
     * Returns public reference, e.g. {@code PAY-3F2A...}.
     *
     * @return public reference, e.g. {@code PAY-3F2A...}
     */
    public String getPaymentRef() {
        return paymentRef;
    }

    /**
     * Returns paying customer (lazy proxy).
     *
     * @return paying customer (lazy proxy)
     */
    public Customer getCustomer() {
        return customer;
    }

    /**
     * Returns receiving merchant (lazy proxy).
     *
     * @return receiving merchant (lazy proxy)
     */
    public Merchant getMerchant() {
        return merchant;
    }

    /**
     * Returns payment method used (lazy proxy).
     *
     * @return payment method used (lazy proxy)
     */
    public PaymentMethod getPaymentMethod() {
        return paymentMethod;
    }

    /**
     * Returns requested (authorized) amount.
     *
     * @return requested (authorized) amount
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
     * Returns captured amount (0 until captured).
     *
     * @return captured amount (0 until captured)
     */
    public BigDecimal getCapturedAmount() {
        return capturedAmount;
    }

    /**
     * Returns total completed refunds.
     *
     * @return total completed refunds
     */
    public BigDecimal getRefundedAmount() {
        return refundedAmount;
    }

    /**
     * Returns current status.
     *
     * @return current status
     */
    public PaymentStatus getStatus() {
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

    /**
     * Returns free-text description, may be {@code null}.
     *
     * @return free-text description, may be {@code null}
     */
    public String getDescription() {
        return description;
    }

    /**
     * Sets the description.
     *
     * @param description new free-text description
     */
    public void setDescription(String description) {
        this.description = description;
    }

    /**
     * Returns failure or cancellation reason, may be {@code null}.
     *
     * @return failure or cancellation reason, may be {@code null}
     */
    public String getFailureReason() {
        return failureReason;
    }

    /**
     * Returns authorization code from the network, may be {@code null}.
     *
     * @return authorization code from the network, may be {@code null}
     */
    public String getAuthorizationCode() {
        return authorizationCode;
    }

    /**
     * Returns when authorized, may be {@code null}.
     *
     * @return when authorized, may be {@code null}
     */
    public Instant getAuthorizedAt() {
        return authorizedAt;
    }

    /**
     * Returns when captured, may be {@code null}.
     *
     * @return when captured, may be {@code null}
     */
    public Instant getCapturedAt() {
        return capturedAt;
    }

    /**
     * Returns when settled, may be {@code null}.
     *
     * @return when settled, may be {@code null}
     */
    public Instant getSettledAt() {
        return settledAt;
    }

    /**
     * Returns refunds of this payment (lazy collection).
     *
     * @return refunds of this payment (lazy collection)
     */
    public List<Refund> getRefunds() {
        return refunds;
    }
}
