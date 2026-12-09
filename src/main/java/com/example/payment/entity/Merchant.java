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
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.NamedQuery;
import jakarta.persistence.SequenceGenerator;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.util.Locale;

/**
 * A merchant (shop) that accepts payments.
 *
 * <p><b>JPA feature: {@code @NamedQuery}.</b> A JPQL query declared on the entity and validated by
 * Hibernate when the application starts (a typo fails fast). Spring Data uses it automatically for the
 * repository method with the same name: {@code MerchantRepository.findActiveByCountry} runs
 * {@code Merchant.findActiveByCountry}. Enum constants in JPQL are written with their fully qualified name.</p>
 */
@Entity
@Table(name = "merchant")
@NamedQuery(name = "Merchant.findActiveByCountry",
        query = "select m from Merchant m"
                + " where m.status = com.example.payment.entity.MerchantStatus.ACTIVE"
                + " and m.countryCode = :countryCode order by m.name")
public class Merchant extends AuditableEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "merchant_seq")
    @SequenceGenerator(name = "merchant_seq", sequenceName = "merchant_seq", allocationSize = 50)
    private Long id;

    @Column(name = "merchant_code", nullable = false, length = 20, unique = true, updatable = false)
    private String merchantCode;

    @Column(nullable = false, length = 120)
    private String name;

    @Column(name = "category_code", nullable = false, length = 4)
    private String categoryCode;

    @Column(name = "country_code", nullable = false, length = 2)
    private String countryCode;

    @Column(name = "settlement_currency", nullable = false, length = 3)
    private String settlementCurrency;

    @Column(name = "fee_rate", nullable = false, precision = 5, scale = 4)
    private BigDecimal feeRate;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private MerchantStatus status = MerchantStatus.ACTIVE;

    /** Required by JPA; not for application code. */
    protected Merchant() {
        // required by JPA; application code uses the other constructor
    }

    /**
     * Creates an ACTIVE merchant.
     *
     * @param merchantCode       unique, immutable business key, e.g. {@code MER-BOOKS01}
     * @param name               display name
     * @param categoryCode       4-digit merchant category code (MCC), e.g. {@code 5942} for book stores
     * @param countryCode        ISO-3166 alpha-2 country code
     * @param settlementCurrency ISO-4217 currency the merchant is paid out in
     * @param feeRate            fee as a fraction, e.g. {@code 0.0200} for 2 %
     */
    public Merchant(String merchantCode, String name, String categoryCode, String countryCode,
                    String settlementCurrency, BigDecimal feeRate) {
        this.merchantCode = merchantCode;
        applyDetails(name, categoryCode, countryCode, settlementCurrency, feeRate);
    }

    /**
     * Replaces the editable fields (the merchant code never changes).
     *
     * @param name               display name
     * @param categoryCode       merchant category code
     * @param countryCode        country code
     * @param settlementCurrency settlement currency
     * @param feeRate            fee rate
     */
    public void update(String name, String categoryCode, String countryCode, String settlementCurrency,
                       BigDecimal feeRate) {
        applyDetails(name, categoryCode, countryCode, settlementCurrency, feeRate);
    }

    // Private (not overridable) so the constructor can call it safely; Hibernate proxies need the public method non-final.
    private void applyDetails(String name, String categoryCode, String countryCode, String settlementCurrency,
                              BigDecimal feeRate) {
        this.name = name;
        this.categoryCode = categoryCode;
        this.countryCode = countryCode.toUpperCase(Locale.ROOT);
        this.settlementCurrency = settlementCurrency.toUpperCase(Locale.ROOT);
        this.feeRate = feeRate;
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
     * Returns unique business key.
     *
     * @return unique business key
     */
    public String getMerchantCode() {
        return merchantCode;
    }

    /**
     * Returns display name.
     *
     * @return display name
     */
    public String getName() {
        return name;
    }

    /**
     * Returns merchant category code (MCC).
     *
     * @return merchant category code (MCC)
     */
    public String getCategoryCode() {
        return categoryCode;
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
     * Returns ISO-4217 settlement currency.
     *
     * @return ISO-4217 settlement currency
     */
    public String getSettlementCurrency() {
        return settlementCurrency;
    }

    /**
     * Returns fee as a fraction of the captured amount.
     *
     * @return fee as a fraction of the captured amount
     */
    public BigDecimal getFeeRate() {
        return feeRate;
    }

    /**
     * Returns merchant status.
     *
     * @return merchant status
     */
    public MerchantStatus getStatus() {
        return status;
    }

    /**
     * Sets the status.
     *
     * @param status new merchant status
     */
    public void setStatus(MerchantStatus status) {
        this.status = status;
    }
}
