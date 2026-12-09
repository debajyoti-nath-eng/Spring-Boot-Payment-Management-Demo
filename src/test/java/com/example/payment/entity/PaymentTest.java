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

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.payment.exception.InvalidPaymentStateException;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.YearMonth;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Plain JUnit 5 tests of the payment state machine and money rules (no Spring, no database).
 */
class PaymentTest {

    private static final Instant NOW = Instant.parse("2026-12-01T10:00:00Z");

    private Payment payment;

    @BeforeEach
    void setUp() {
        Customer customer = new Customer("Test User", "Test@Example.com", null, "in");
        Merchant merchant = new Merchant("MER-TEST01", "Test Shop", "5411", "in", "inr", new BigDecimal("0.0100"));
        PaymentMethod method = new PaymentMethod(PaymentMethodType.CARD, "tok_test000000000001", CardBrand.VISA,
                "4242", 12, 2030, "TEST USER");
        customer.addPaymentMethod(method);
        payment = new Payment(customer, merchant, method, new BigDecimal("100"), "inr", "key-00000001", "test");
    }

    @Test
    void newPaymentIsInitiatedWithNormalisedMoneyAndReference() {
        assertThat(payment.getStatus()).isEqualTo(PaymentStatus.INITIATED);
        assertThat(payment.getAmount()).isEqualByComparingTo("100.00").hasToString("100.00");
        assertThat(payment.getCurrency()).isEqualTo("INR");
        assertThat(payment.getPaymentRef()).startsWith("PAY-").hasSize(36);
        assertThat(payment.getCapturedAmount()).hasToString("0.00");
        assertThat(payment.getCustomer().getEmail()).isEqualTo("test@example.com");
        assertThat(payment.getCustomer().getCountryCode()).isEqualTo("IN");
        assertThat(payment.getMerchant().getSettlementCurrency()).isEqualTo("INR");
    }

    @Test
    void fullLifecycleAuthorizeCapturePartialRefundSettle() {
        payment.authorize("A12345", NOW);
        assertThat(payment.getAuthorizationCode()).isEqualTo("A12345");
        assertThat(payment.getAuthorizedAt()).isEqualTo(NOW);

        BigDecimal captured = payment.capture(new BigDecimal("80"), NOW);
        assertThat(captured).isEqualByComparingTo("80");
        assertThat(payment.getStatus()).isEqualTo(PaymentStatus.CAPTURED);
        assertThat(payment.getRefundableAmount()).isEqualByComparingTo("80");

        payment.registerRefund(new BigDecimal("30"));
        assertThat(payment.getRefundedAmount()).isEqualByComparingTo("30");
        assertThat(payment.getRefundableAmount()).isEqualByComparingTo("50");

        payment.settle(NOW);
        assertThat(payment.getStatus()).isEqualTo(PaymentStatus.SETTLED);
        assertThat(payment.getSettledAt()).isEqualTo(NOW);
        payment.registerRefund(new BigDecimal("50"));   // settled payments can still be refunded
        assertThat(payment.getRefundableAmount()).isZero();
    }

    @Test
    void fullCaptureWhenNoAmountGiven() {
        payment.authorize("A1", NOW);
        assertThat(payment.capture(null, NOW)).isEqualByComparingTo("100");
        assertThat(payment.getCapturedAt()).isEqualTo(NOW);
    }

    @Test
    void captureMoreThanAuthorizedIsRejected() {
        payment.authorize("A1", NOW);
        assertThatThrownBy(() -> payment.capture(new BigDecimal("100.01"), NOW))
                .isInstanceOf(InvalidPaymentStateException.class).hasMessageContaining("exceeds");
    }

    @Test
    void illegalTransitionsAreRejected() {
        assertThatThrownBy(() -> payment.capture(null, NOW)).isInstanceOf(InvalidPaymentStateException.class)
                .hasMessageContaining("INITIATED");
        assertThatThrownBy(() -> payment.settle(NOW)).isInstanceOf(InvalidPaymentStateException.class);
        assertThatThrownBy(() -> payment.registerRefund(BigDecimal.ONE))
                .isInstanceOf(InvalidPaymentStateException.class).hasMessageContaining("cannot be refunded");
    }

    @Test
    void refundAboveCapturedIsRejected() {
        payment.authorize("A1", NOW);
        payment.capture(new BigDecimal("10"), NOW);
        assertThatThrownBy(() -> payment.registerRefund(new BigDecimal("10.01")))
                .isInstanceOf(InvalidPaymentStateException.class).hasMessageContaining("refundable");
    }

    @Test
    void cancelReportsWhetherAnAuthorizationWasVoided() {
        assertThat(payment.cancel("changed mind")).isFalse();
        assertThat(payment.getFailureReason()).isEqualTo("changed mind");

        Payment other = new Payment(payment.getCustomer(), payment.getMerchant(), payment.getPaymentMethod(),
                BigDecimal.TEN, "INR", "key-00000002", null);
        other.authorize("A2", NOW);
        assertThat(other.cancel(null)).isTrue();
        assertThat(other.getStatus()).isEqualTo(PaymentStatus.CANCELLED);
    }

    @Test
    void failStoresReason() {
        payment.fail("Card expired");
        assertThat(payment.getStatus()).isEqualTo(PaymentStatus.FAILED);
        assertThat(payment.getFailureReason()).isEqualTo("Card expired");
        assertThatThrownBy(() -> payment.authorize("A", NOW)).isInstanceOf(InvalidPaymentStateException.class);
    }

    @Test
    void statusRulesAreConsistent() {
        assertThat(PaymentStatus.INITIATED.canTransitionTo(PaymentStatus.AUTHORIZED)).isTrue();
        assertThat(PaymentStatus.AUTHORIZED.canTransitionTo(PaymentStatus.CAPTURED)).isTrue();
        assertThat(PaymentStatus.CAPTURED.canTransitionTo(PaymentStatus.CANCELLED)).isFalse();
        assertThat(PaymentStatus.SETTLED.allowedTransitions()).isEmpty();
        assertThat(PaymentStatus.FAILED.allowedTransitions()).isEmpty();
        assertThat(PaymentStatus.CAPTURED.isRefundable()).isTrue();
        assertThat(PaymentStatus.AUTHORIZED.isRefundable()).isFalse();
    }

    @Test
    void paymentMethodMaskingAndExpiry() {
        PaymentMethod card = payment.getPaymentMethod();
        assertThat(card.getMaskedNumber()).isEqualTo("VISA **** 4242");
        assertThat(card.isExpired(YearMonth.of(2030, 12))).isFalse();
        assertThat(card.isExpired(YearMonth.of(2031, 1))).isTrue();

        PaymentMethod wallet = new PaymentMethod(PaymentMethodType.WALLET, "tok_wallet0000000001", null, "9876",
                null, null, null);
        assertThat(wallet.getMaskedNumber()).isEqualTo("WALLET **** 9876");
        assertThat(wallet.isExpired(YearMonth.of(2099, 1))).isFalse();

        Customer owner = card.getCustomer();
        owner.removePaymentMethod(card);
        assertThat(owner.getPaymentMethods()).isEmpty();
        assertThat(card.getCustomer()).isNull();
    }

    @Test
    void refundAndLedgerUsePaymentCurrencyAndScale() {
        Refund refund = new Refund(payment, new BigDecimal("5"), "reason", "rkey-0000001");
        assertThat(refund.getCurrency()).isEqualTo("INR");
        assertThat(refund.getAmount()).hasToString("5.00");
        assertThat(refund.getStatus()).isEqualTo(RefundStatus.PENDING);
        refund.complete();
        assertThat(refund.getStatus()).isEqualTo(RefundStatus.COMPLETED);
        assertThat(refund.getRefundRef()).startsWith("RFD-");

        LedgerTransaction entry = new LedgerTransaction(payment, refund, TransactionType.REFUND, new BigDecimal("5"), "r");
        assertThat(entry.getCurrency()).isEqualTo("INR");
        assertThat(entry.getAmount()).hasToString("5.00");
        assertThat(entry.getRefund()).isSameAs(refund);
    }
}
