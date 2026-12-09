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
package com.example.payment.dto;

import com.example.payment.entity.CardBrand;
import com.example.payment.entity.PaymentMethod;
import com.example.payment.entity.PaymentMethodType;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.time.YearMonth;
import java.time.ZoneOffset;

/**
 * A payment method as returned by the API: masked, and without the vault token.
 *
 * @param id           database id
 * @param customerId   owning customer
 * @param type         payment method type
 * @param brand        card brand
 * @param last4        last four digits
 * @param maskedNumber display form, e.g. {@code VISA **** 4242}
 * @param expiryMonth  expiry month
 * @param expiryYear   expiry year
 * @param holderName   holder name
 * @param defaultMethod whether it is the customer's default
 * @param enabled      whether new payments may use it
 * @param expired      whether the card has expired
 * @param version      optimistic-locking version
 * @param createdAt    creation time
 */
@Schema(description = "Masked payment method (the token is never returned)")
public record PaymentMethodResponse(
        @Schema(example = "1") Long id,
        @Schema(example = "1") Long customerId,
        @Schema(example = "CARD") PaymentMethodType type,
        @Schema(example = "VISA") CardBrand brand,
        @Schema(example = "4242") String last4,
        @Schema(example = "VISA **** 4242") String maskedNumber,
        @Schema(example = "12") Integer expiryMonth,
        @Schema(example = "2029") Integer expiryYear,
        @Schema(example = "AARAV SHARMA") String holderName,
        boolean defaultMethod,
        boolean enabled,
        boolean expired,
        @Schema(example = "0") Long version,
        Instant createdAt) {

    /**
     * Maps an entity. Must be called inside a transaction or with the customer already loaded, because it
     * reads the customer id (which Hibernate serves from the proxy without a query).
     *
     * @param m the entity
     * @return the DTO
     */
    public static PaymentMethodResponse from(PaymentMethod m) {
        return new PaymentMethodResponse(m.getId(), m.getCustomer().getId(), m.getType(), m.getBrand(), m.getLast4(),
                m.getMaskedNumber(), m.getExpiryMonth(), m.getExpiryYear(), m.getHolderName(), m.isDefaultMethod(),
                m.isEnabled(), m.isExpired(YearMonth.now(ZoneOffset.UTC)), m.getVersion(), m.getCreatedAt());
    }
}
