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
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.payment.config.PaymentProperties;
import com.example.payment.dto.CaptureRequest;
import com.example.payment.dto.PaymentPatchRequest;
import com.example.payment.dto.PaymentRequest;
import com.example.payment.entity.Customer;
import com.example.payment.entity.CustomerStatus;
import com.example.payment.entity.Merchant;
import com.example.payment.entity.MerchantStatus;
import com.example.payment.entity.Payment;
import com.example.payment.entity.PaymentMethod;
import com.example.payment.entity.PaymentStatus;
import com.example.payment.entity.TransactionType;
import com.example.payment.exception.IdempotencyConflictException;
import com.example.payment.exception.InvalidPaymentStateException;
import com.example.payment.exception.InvalidReferenceException;
import com.example.payment.exception.PaymentDeclinedException;
import com.example.payment.exception.PreconditionFailedException;
import com.example.payment.exception.PreconditionRequiredException;
import com.example.payment.exception.ResourceNotFoundException;
import com.example.payment.repository.CustomerRepository;
import com.example.payment.repository.MerchantRepository;
import com.example.payment.repository.PaymentMethodRepository;
import com.example.payment.repository.PaymentRepository;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/**
 * Unit tests of {@link PaymentService} with Mockito mocks: no Spring context and no database, so they run
 * in milliseconds and test the business rules in isolation.
 */
@ExtendWith(MockitoExtension.class)
class PaymentServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-01T12:00:00Z");

    @Mock private PaymentRepository paymentRepository;
    @Mock private CustomerRepository customerRepository;
    @Mock private MerchantRepository merchantRepository;
    @Mock private PaymentMethodRepository paymentMethodRepository;
    @Mock private PaymentGateway gateway;
    @Mock private LedgerService ledgerService;
    @Mock private PaymentFailureRecorder failureRecorder;

    private PaymentService service;

    @BeforeEach
    void setUp() {
        PaymentProperties props = new PaymentProperties(new PaymentProperties.Gateway(new BigDecimal("50000")),
                new PaymentProperties.Settlement(24));
        service = new PaymentService(paymentRepository, customerRepository, merchantRepository,
                paymentMethodRepository, gateway, ledgerService, failureRecorder, props,
                Clock.fixed(NOW, ZoneOffset.UTC));
    }

    private static PaymentRequest request(String amount) {
        return new PaymentRequest(1L, 1L, 1L, new BigDecimal(amount), "INR", "books");
    }

    @Test
    void createSavesNewInitiatedPayment() {
        Customer c = TestData.customer(1);
        Merchant m = TestData.merchant(1);
        PaymentMethod pm = TestData.card(1, c, 2099);
        when(paymentRepository.findByIdempotencyKey("key-1")).thenReturn(Optional.empty());
        when(customerRepository.findById(1L)).thenReturn(Optional.of(c));
        when(merchantRepository.findById(1L)).thenReturn(Optional.of(m));
        when(paymentMethodRepository.findByIdAndCustomerId(1L, 1L)).thenReturn(Optional.of(pm));
        when(paymentRepository.save(any(Payment.class))).thenAnswer(inv -> TestData.withId(inv.getArgument(0), 99L));

        PaymentService.CreateResult result = service.create(request("10.00"), "key-1");

        assertThat(result.replayed()).isFalse();
        assertThat(result.payment().id()).isEqualTo(99L);
        assertThat(result.payment().status()).isEqualTo(PaymentStatus.INITIATED);
        assertThat(result.payment().paymentMethod()).isEqualTo("VISA **** 4242");
    }

    @Test
    void createReplaysSameRequestAndRejectsDifferentOne() {
        Payment existing = TestData.payment(7, "10.00");
        when(paymentRepository.findByIdempotencyKey("key-1")).thenReturn(Optional.of(existing));

        assertThat(service.create(request("10"), "key-1").replayed()).isTrue();
        assertThatThrownBy(() -> service.create(request("11"), "key-1"))
                .isInstanceOf(IdempotencyConflictException.class);
        verify(paymentRepository, never()).save(any());
    }

    @Test
    void createRejectsUnusableReferences() {
        when(paymentRepository.findByIdempotencyKey(anyString())).thenReturn(Optional.empty());
        when(customerRepository.findById(1L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.create(request("1"), "k1")).isInstanceOf(InvalidReferenceException.class)
                .hasMessageContaining("Customer 1");

        Customer suspended = TestData.customer(1);
        suspended.setStatus(CustomerStatus.SUSPENDED);
        when(customerRepository.findById(1L)).thenReturn(Optional.of(suspended));
        assertThatThrownBy(() -> service.create(request("1"), "k2")).hasMessageContaining("SUSPENDED");

        Customer c = TestData.customer(1);
        when(customerRepository.findById(1L)).thenReturn(Optional.of(c));
        Merchant m = TestData.merchant(1);
        m.setStatus(MerchantStatus.SUSPENDED);
        when(merchantRepository.findById(1L)).thenReturn(Optional.of(m));
        assertThatThrownBy(() -> service.create(request("1"), "k3")).hasMessageContaining("Merchant 1 is SUSPENDED");

        when(merchantRepository.findById(1L)).thenReturn(Optional.of(TestData.merchant(1)));
        when(paymentMethodRepository.findByIdAndCustomerId(1L, 1L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.create(request("1"), "k4")).hasMessageContaining("does not belong");

        PaymentMethod disabled = TestData.card(1, c, 2099);
        disabled.setEnabled(false);
        when(paymentMethodRepository.findByIdAndCustomerId(1L, 1L)).thenReturn(Optional.of(disabled));
        assertThatThrownBy(() -> service.create(request("1"), "k5")).hasMessageContaining("disabled");
    }

    @Test
    void authorizeApprovedWritesLedgerEntry() {
        Payment p = TestData.payment(5, "100");
        when(paymentRepository.findDetailedById(5L)).thenReturn(Optional.of(p));
        when(gateway.authorize(p)).thenReturn(AuthorizationResult.approved("A11111"));

        assertThat(service.authorize(5L).status()).isEqualTo(PaymentStatus.AUTHORIZED);
        verify(ledgerService).record(eq(p), isNull(), eq(TransactionType.AUTHORIZATION), any(), anyString());
    }

    @Test
    void authorizeDeclinedMarksFailedInNewTransactionAndThrows() {
        Payment p = TestData.payment(5, "100");
        when(paymentRepository.findDetailedById(5L)).thenReturn(Optional.of(p));
        when(gateway.authorize(p)).thenReturn(AuthorizationResult.declined("Card expired"));

        assertThatThrownBy(() -> service.authorize(5L)).isInstanceOf(PaymentDeclinedException.class)
                .hasMessageContaining("Card expired");
        verify(failureRecorder).markFailed(5L, "Card expired");
        verify(ledgerService, never()).record(any(), any(), any(), any(), any());
    }

    @Test
    void authorizeRejectsWrongStatus() {
        Payment p = TestData.payment(5, "100");
        p.cancel(null);
        when(paymentRepository.findDetailedById(5L)).thenReturn(Optional.of(p));
        assertThatThrownBy(() -> service.authorize(5L)).isInstanceOf(InvalidPaymentStateException.class);
    }

    @Test
    void captureUsesPessimisticLockAndRecordsPartialCapture() {
        Payment p = TestData.payment(5, "100");
        p.authorize("A1", NOW);
        when(paymentRepository.findByIdForUpdate(5L)).thenReturn(Optional.of(p));

        assertThat(service.capture(5L, new CaptureRequest(new BigDecimal("40"))).capturedAmount()).isEqualByComparingTo("40");
        verify(ledgerService).record(eq(p), isNull(), eq(TransactionType.CAPTURE), any(), eq("Partial capture"));
    }

    @Test
    void cancelVoidsAuthorization() {
        Payment p = TestData.payment(5, "100");
        p.authorize("A1", NOW);
        when(paymentRepository.findDetailedById(5L)).thenReturn(Optional.of(p));
        assertThat(service.cancel(5L, null).status()).isEqualTo(PaymentStatus.CANCELLED);
        verify(ledgerService).record(eq(p), isNull(), eq(TransactionType.VOID), any(), anyString());
    }

    @Test
    void patchRequiresAndChecksIfMatch() {
        PaymentPatchRequest body = new PaymentPatchRequest("new");
        assertThatThrownBy(() -> service.patch(5L, body, null)).isInstanceOf(PreconditionRequiredException.class);

        Payment p = TestData.payment(5, "100");   // version is null before the first save
        when(paymentRepository.findDetailedById(5L)).thenReturn(Optional.of(p));
        assertThatThrownBy(() -> service.patch(5L, body, 3L)).isInstanceOf(PreconditionFailedException.class);
    }

    @Test
    void settleBatchSettlesAndRecordsLedger() {
        when(paymentRepository.findIdsReadyForSettlement(NOW.minusSeconds(24 * 3600))).thenReturn(List.of());
        assertThat(service.settleBatch().affected()).isZero();

        Payment p = TestData.payment(5, "100");
        p.authorize("A1", NOW);
        p.capture(null, NOW);
        p.settle(NOW);
        when(paymentRepository.findIdsReadyForSettlement(any())).thenReturn(List.of(5L));
        when(paymentRepository.markSettled(anyCollection(), eq(NOW), anyString())).thenReturn(1);
        when(paymentRepository.findAllById(List.of(5L))).thenReturn(List.of(p));
        assertThat(service.settleBatch().affected()).isEqualTo(1);
        verify(ledgerService).record(eq(p), isNull(), eq(TransactionType.SETTLEMENT), any(), anyString());
    }

    @Test
    void deleteOnlyInitiated() {
        Payment p = TestData.payment(5, "100");
        when(paymentRepository.findById(5L)).thenReturn(Optional.of(p));
        service.delete(5L);
        verify(paymentRepository).delete(p);

        p.cancel(null);
        assertThatThrownBy(() -> service.delete(5L)).isInstanceOf(InvalidPaymentStateException.class);
        when(paymentRepository.findById(6L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.delete(6L)).isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void allowedActionsFollowStatus() {
        Payment p = TestData.payment(5, "100");
        when(paymentRepository.findById(5L)).thenReturn(Optional.of(p));
        assertThat(service.allowedActions(5L)).containsExactly("authorize", "cancel");
        p.authorize("A", NOW);
        assertThat(service.allowedActions(5L)).containsExactly("capture", "cancel");
        p.capture(null, NOW);
        assertThat(service.allowedActions(5L)).containsExactly("settle", "refund");
    }
}
