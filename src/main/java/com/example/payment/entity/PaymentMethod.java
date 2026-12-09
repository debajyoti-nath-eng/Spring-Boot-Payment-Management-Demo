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
import java.time.YearMonth;

/**
 * A <b>tokenised</b> payment method of a {@link Customer}: card, bank account or wallet.
 *
 * <p><b>Card-data safety (PCI DSS):</b> this entity never holds a card number (PAN) or a CVV. The client
 * (or a PCI-certified vault in front of this API) exchanges the card for an opaque {@code token}; the API
 * stores only that token, the brand, the last four digits and the expiry, which are enough to show
 * "VISA **** 4242" to the customer. See {@link #getMaskedNumber()}.</p>
 *
 * <p><b>JPA relationship: {@code @ManyToOne(fetch = LAZY)}</b>, the owning side of
 * {@code Customer.paymentMethods}: it holds the {@code customer_id} foreign key. To-one associations are
 * EAGER by default in JPA; making them LAZY avoids loading the customer whenever a payment method is read.</p>
 */
@Entity
@Table(name = "payment_method")
public class PaymentMethod extends AuditableEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "payment_method_seq")
    @SequenceGenerator(name = "payment_method_seq", sequenceName = "payment_method_seq", allocationSize = 50)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "customer_id", nullable = false)
    private Customer customer;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private PaymentMethodType type;

    @Column(nullable = false, length = 80, unique = true, updatable = false)
    private String token;

    @Enumerated(EnumType.STRING)
    @Column(length = 20)
    private CardBrand brand;

    @Column(nullable = false, length = 4)
    private String last4;

    @Column(name = "expiry_month")
    private Integer expiryMonth;

    @Column(name = "expiry_year")
    private Integer expiryYear;

    @Column(name = "holder_name", length = 120)
    private String holderName;

    @Column(name = "is_default", nullable = false)
    private boolean defaultMethod;

    @Column(nullable = false)
    private boolean enabled = true;

    /** Required by JPA; not for application code. */
    protected PaymentMethod() {
        // required by JPA; application code uses the other constructor
    }

    /**
     * Creates an enabled payment method.
     *
     * @param type        card, bank account or wallet
     * @param token       opaque vault token, e.g. {@code tok_...}
     * @param brand       card brand ({@code null} for non-cards)
     * @param last4       last four digits of the card / account
     * @param expiryMonth card expiry month 1-12 ({@code null} for non-cards)
     * @param expiryYear  card expiry year ({@code null} for non-cards)
     * @param holderName  name on the card / account, may be {@code null}
     */
    public PaymentMethod(PaymentMethodType type, String token, CardBrand brand, String last4,
                         Integer expiryMonth, Integer expiryYear, String holderName) {
        this.type = type;
        this.token = token;
        this.brand = brand;
        this.last4 = last4;
        this.expiryMonth = expiryMonth;
        this.expiryYear = expiryYear;
        this.holderName = holderName;
    }

    /**
     * Whether the card has expired at the given month. Non-card methods never expire.
     *
     * @param now the current month
     * @return {@code true} if the expiry month is before {@code now}
     */
    public boolean isExpired(YearMonth now) {
        if (expiryMonth == null || expiryYear == null) {
            return false;
        }
        return YearMonth.of(expiryYear, expiryMonth).isBefore(now);
    }

    /**
     * Display form that is safe to show and log, e.g. {@code VISA **** 4242} or {@code WALLET **** 9876}.
     *
     * @return masked representation
     */
    public String getMaskedNumber() {
        String label = brand != null ? brand.name() : type.name();
        return label + " **** " + last4;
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
     * Returns owning customer (lazy proxy).
     *
     * @return owning customer (lazy proxy)
     */
    public Customer getCustomer() {
        return customer;
    }

    /**
     * Sets the customer.
     *
     * @param customer owning customer; package-private use through {@link Customer#addPaymentMethod}
     */
    void setCustomer(Customer customer) {
        this.customer = customer;
    }

    /**
     * Returns payment method type.
     *
     * @return payment method type
     */
    public PaymentMethodType getType() {
        return type;
    }

    /**
     * Returns opaque vault token (never a card number).
     *
     * @return opaque vault token (never a card number)
     */
    public String getToken() {
        return token;
    }

    /**
     * Returns card brand, or {@code null}.
     *
     * @return card brand, or {@code null}
     */
    public CardBrand getBrand() {
        return brand;
    }

    /**
     * Returns last four digits.
     *
     * @return last four digits
     */
    public String getLast4() {
        return last4;
    }

    /**
     * Returns expiry month, or {@code null}.
     *
     * @return expiry month, or {@code null}
     */
    public Integer getExpiryMonth() {
        return expiryMonth;
    }

    /**
     * Returns expiry year, or {@code null}.
     *
     * @return expiry year, or {@code null}
     */
    public Integer getExpiryYear() {
        return expiryYear;
    }

    /**
     * Returns holder name, or {@code null}.
     *
     * @return holder name, or {@code null}
     */
    public String getHolderName() {
        return holderName;
    }

    /**
     * Returns whether this is the customer's default method.
     *
     * @return whether this is the customer's default method
     */
    public boolean isDefaultMethod() {
        return defaultMethod;
    }

    /**
     * Sets the defaultMethod.
     *
     * @param defaultMethod whether this is the customer's default method
     */
    public void setDefaultMethod(boolean defaultMethod) {
        this.defaultMethod = defaultMethod;
    }

    /**
     * Returns whether new payments may use this method.
     *
     * @return whether new payments may use this method
     */
    public boolean isEnabled() {
        return enabled;
    }

    /**
     * Sets the enabled.
     *
     * @param enabled whether new payments may use this method
     */
    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }
}
