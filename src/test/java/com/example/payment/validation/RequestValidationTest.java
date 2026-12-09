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
package com.example.payment.validation;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.payment.dto.MerchantRequest;
import com.example.payment.dto.PaymentMethodRequest;
import com.example.payment.dto.PaymentRequest;
import com.example.payment.entity.CardBrand;
import com.example.payment.entity.MerchantStatus;
import com.example.payment.entity.PaymentMethodType;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * Bean Validation tests with a plain {@link Validator}: the custom constraints and the validation groups.
 */
class RequestValidationTest {

    private static ValidatorFactory factory;
    private static Validator validator;

    @BeforeAll
    static void init() {
        factory = Validation.buildDefaultValidatorFactory();
        validator = factory.getValidator();
    }

    @AfterAll
    static void close() {
        factory.close();
    }

    private static Set<String> fields(Set<? extends ConstraintViolation<?>> violations) {
        return violations.stream().map(v -> v.getPropertyPath().toString()).collect(Collectors.toSet());
    }

    @Test
    void currencyValidatorAcceptsIsoCodesOnly() {
        CurrencyValidator v = new CurrencyValidator();
        assertThat(v.isValid(null, null)).isTrue();
        assertThat(v.isValid("INR", null)).isTrue();
        assertThat(v.isValid("inr", null)).isFalse();
        assertThat(v.isValid("ABC", null)).isFalse();
        assertThat(v.isValid("US", null)).isFalse();
    }

    @Test
    void paymentRequestValidation() {
        PaymentRequest ok = new PaymentRequest(1L, 1L, 1L, new BigDecimal("10.50"), "INR", null);
        assertThat(validator.validate(ok)).isEmpty();
        PaymentRequest bad = new PaymentRequest(null, -1L, 1L, new BigDecimal("0.001"), "XYZ", null);
        assertThat(fields(validator.validate(bad))).containsExactlyInAnyOrder("customerId", "merchantId", "amount", "currency");
    }

    @Test
    void cardNeedsBrandAndExpiryAndMustNotBeExpired() {
        PaymentMethodRequest missing = new PaymentMethodRequest(PaymentMethodType.CARD, "tok_abcdefghijkl1",
                null, "4242", null, null, null, null);
        assertThat(fields(validator.validate(missing))).contains("brand", "expiryMonth", "expiryYear");

        PaymentMethodRequest expired = new PaymentMethodRequest(PaymentMethodType.CARD, "tok_abcdefghijkl1",
                CardBrand.VISA, "4242", 1, 2020, null, null);
        assertThat(fields(validator.validate(expired))).containsExactly("expiryYear");
    }

    @Test
    void cardNumberIsNeverAcceptedAsToken() {
        PaymentMethodRequest pan = new PaymentMethodRequest(PaymentMethodType.CARD, "4111111111111111",
                CardBrand.VISA, "1111", 12, 2099, null, null);
        assertThat(fields(validator.validate(pan))).containsExactly("token");
    }

    @Test
    void nonCardMustNotCarryCardDetails() {
        PaymentMethodRequest wallet = new PaymentMethodRequest(PaymentMethodType.WALLET, "tok_abcdefghijkl1",
                CardBrand.VISA, "4242", 1, 2030, null, null);
        assertThat(fields(validator.validate(wallet))).contains("brand", "expiryMonth");
        PaymentMethodRequest ok = new PaymentMethodRequest(PaymentMethodType.BANK_ACCOUNT, "tok_abcdefghijkl1",
                null, "4242", null, null, "A B", true);
        assertThat(validator.validate(ok)).isEmpty();
    }

    @Test
    void cardDetailsValidatorUsesInjectedClock() {
        Clock clock = Clock.fixed(Instant.parse("2030-06-15T00:00:00Z"), ZoneOffset.UTC);
        CardDetailsValidator v = new CardDetailsValidator(clock);
        assertThat(v.isValid(null, null)).isTrue();
    }

    @Test
    void merchantGroupsApplyDifferentRules() {
        MerchantRequest create = new MerchantRequest("MER-SHOP001", "Shop", "5411", "IN", "INR",
                new BigDecimal("0.0100"), null);
        assertThat(validator.validate(create, ValidationGroups.Create.class)).isEmpty();
        // the same body is invalid for an update: code must be absent and status present
        assertThat(fields(validator.validate(create, ValidationGroups.Update.class)))
                .containsExactlyInAnyOrder("merchantCode", "status");

        MerchantRequest update = new MerchantRequest(null, "Shop", "5411", "IN", "INR", new BigDecimal("0.0100"),
                MerchantStatus.ACTIVE);
        assertThat(validator.validate(update, ValidationGroups.Update.class)).isEmpty();
        assertThat(fields(validator.validate(update, ValidationGroups.Create.class)))
                .containsExactlyInAnyOrder("merchantCode", "status");
    }
}
