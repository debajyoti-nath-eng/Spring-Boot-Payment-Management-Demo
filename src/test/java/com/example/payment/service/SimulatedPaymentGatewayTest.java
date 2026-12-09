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
package com.example.payment.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.payment.config.PaymentProperties;
import com.example.payment.entity.CustomerStatus;
import com.example.payment.entity.Payment;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;

/**
 * Tests for the decline rules of {@link SimulatedPaymentGateway}.
 */
class SimulatedPaymentGatewayTest {

    private final SimulatedPaymentGateway gateway = new SimulatedPaymentGateway(
            new PaymentProperties(new PaymentProperties.Gateway(new BigDecimal("1000.00")),
                    new PaymentProperties.Settlement(24)),
            Clock.fixed(Instant.parse("2026-12-01T00:00:00Z"), ZoneOffset.UTC));

    @Test
    void approvesWithSixCharacterCode() {
        AuthorizationResult result = gateway.authorize(TestData.payment(1, "999.99"));
        assertThat(result.approved()).isTrue();
        assertThat(result.authorizationCode()).matches("A\\d{5}");
        assertThat(result.declineReason()).isNull();
    }

    @Test
    void declinesAboveLimit() {
        assertThat(gateway.authorize(TestData.payment(1, "1000.01")).declineReason()).contains("limit");
    }

    @Test
    void declinesSuspendedCustomerDisabledMethodAndExpiredCard() {
        Payment p = TestData.payment(1, "10");
        p.getCustomer().setStatus(CustomerStatus.SUSPENDED);
        assertThat(gateway.authorize(p).declineReason()).contains("SUSPENDED");

        Payment disabled = TestData.payment(2, "10");
        disabled.getPaymentMethod().setEnabled(false);
        assertThat(gateway.authorize(disabled).declineReason()).contains("disabled");

        var owner = TestData.customer(5);
        Payment expired = new Payment(owner, TestData.merchant(1), TestData.card(9, owner, 2025), BigDecimal.TEN,
                "INR", "key-expired-01", null);
        assertThat(gateway.authorize(expired).declineReason()).isEqualTo("Card expired");
    }
}
