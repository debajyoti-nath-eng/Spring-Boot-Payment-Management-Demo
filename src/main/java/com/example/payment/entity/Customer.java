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

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.SequenceGenerator;
import jakarta.persistence.Table;
import java.util.ArrayList;
import java.util.List;

/**
 * A paying customer.
 *
 * <p><b>JPA relationship: {@code @OneToMany(mappedBy = "customer")}</b> to {@link PaymentMethod}. The
 * foreign key lives in {@code payment_method.customer_id}, so the {@code PaymentMethod} side owns the
 * relationship and this side is the inverse ("mappedBy") side. {@code cascade = ALL} and
 * {@code orphanRemoval = true} mean payment methods are saved and deleted together with their customer.
 * The collection is LAZY (the default for to-many): it is loaded only when used, or eagerly with a JPQL
 * {@code join fetch} (see {@code CustomerRepository.findWithPaymentMethodsById}).</p>
 */
@Entity
@Table(name = "customer")
public class Customer extends AuditableEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "customer_seq")
    @SequenceGenerator(name = "customer_seq", sequenceName = "customer_seq", allocationSize = 50)
    private Long id;

    @Column(name = "full_name", nullable = false, length = 120)
    private String fullName;

    @Column(nullable = false, length = 254, unique = true)
    private String email;

    @Column(length = 20)
    private String phone;

    @Column(name = "country_code", nullable = false, length = 2)
    private String countryCode;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private CustomerStatus status = CustomerStatus.ACTIVE;

    @OneToMany(mappedBy = "customer", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("id ASC")
    private List<PaymentMethod> paymentMethods = new ArrayList<>();

    /** Required by JPA; not for application code. */
    protected Customer() {
        // required by JPA; application code uses the other constructor
    }

    /**
     * Creates an ACTIVE customer.
     *
     * @param fullName    full name
     * @param email       unique e-mail address (stored in lower case)
     * @param phone       optional phone number in E.164 format
     * @param countryCode ISO-3166 alpha-2 country code
     */
    public Customer(String fullName, String email, String phone, String countryCode) {
        applyDetails(fullName, email, phone, countryCode);
    }

    /**
     * Replaces the editable details (used by PUT and PATCH).
     *
     * @param fullName    full name
     * @param email       e-mail address
     * @param phone       phone number, may be {@code null}
     * @param countryCode ISO-3166 alpha-2 country code
     */
    public void updateDetails(String fullName, String email, String phone, String countryCode) {
        applyDetails(fullName, email, phone, countryCode);
    }

    // Private (not overridable) so the constructor can call it safely; Hibernate proxies need the public method non-final.
    private void applyDetails(String fullName, String email, String phone, String countryCode) {
        this.fullName = fullName;
        this.email = email.toLowerCase(java.util.Locale.ROOT);
        this.phone = phone;
        this.countryCode = countryCode.toUpperCase(java.util.Locale.ROOT);
    }

    /**
     * Adds a payment method and sets the back-reference, keeping both sides of the relationship in sync.
     *
     * @param method the new payment method
     */
    public void addPaymentMethod(PaymentMethod method) {
        paymentMethods.add(method);
        method.setCustomer(this);
    }

    /**
     * Removes a payment method; {@code orphanRemoval} deletes its row on flush.
     *
     * @param method the payment method to remove
     */
    public void removePaymentMethod(PaymentMethod method) {
        paymentMethods.remove(method);
        method.setCustomer(null);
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
     * Returns full name.
     *
     * @return full name
     */
    public String getFullName() {
        return fullName;
    }

    /**
     * Returns e-mail address (lower case).
     *
     * @return e-mail address (lower case)
     */
    public String getEmail() {
        return email;
    }

    /**
     * Returns phone number, may be {@code null}.
     *
     * @return phone number, may be {@code null}
     */
    public String getPhone() {
        return phone;
    }

    /**
     * Returns ISO-3166 alpha-2 country code.
     *
     * @return ISO-3166 alpha-2 country code
     */
    public String getCountryCode() {
        return countryCode;
    }

    /**
     * Returns life-cycle status.
     *
     * @return life-cycle status
     */
    public CustomerStatus getStatus() {
        return status;
    }

    /**
     * Sets the status.
     *
     * @param status new life-cycle status
     */
    public void setStatus(CustomerStatus status) {
        this.status = status;
    }

    /**
     * Returns the customer's payment methods (lazy collection).
     *
     * @return the customer's payment methods (lazy collection)
     */
    public List<PaymentMethod> getPaymentMethods() {
        return paymentMethods;
    }
}
