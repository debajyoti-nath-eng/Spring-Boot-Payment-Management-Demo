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
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.payment.dto.RefundRequest;
import com.example.payment.entity.Payment;
import com.example.payment.entity.Refund;
import com.example.payment.entity.TransactionType;
import com.example.payment.exception.IdempotencyConflictException;
import com.example.payment.exception.InvalidPaymentStateException;
import com.example.payment.exception.ResourceNotFoundException;
import com.example.payment.repository.PaymentRepository;
import com.example.payment.repository.RefundRepository;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/**
 * Unit tests of {@link RefundService}.
 */
@ExtendWith(MockitoExtension.class)
class RefundServiceTest {

    @Mock private RefundRepository refundRepository;
    @Mock private PaymentRepository paymentRepository;
    @Mock private LedgerService ledgerService;
    @InjectMocks private RefundService service;

    private static Payment captured(String amount) {
        Payment p = TestData.payment(5, amount);
        p.authorize("A1", Instant.EPOCH);
        p.capture(null, Instant.EPOCH);
        return p;
    }

    @Test
    void fullRefundWhenAmountOmitted() {
        Payment p = captured("100");
        when(refundRepository.findByIdempotencyKey("rk-0001")).thenReturn(Optional.empty());
        when(paymentRepository.findByIdForUpdate(5L)).thenReturn(Optional.of(p));
        when(refundRepository.sumCompletedByPayment(5L)).thenReturn(BigDecimal.ZERO);

        RefundService.RefundResult result = service.refund(5L, new RefundRequest(null, "returned"), "rk-0001");

        assertThat(result.replayed()).isFalse();
        assertThat(result.refund().amount()).isEqualByComparingTo("100");
        assertThat(p.getRefundableAmount()).isZero();
        verify(ledgerService).record(eq(p), any(Refund.class), eq(TransactionType.REFUND), any(), anyString());
    }

    @Test
    void rejectsWhenRefundRowsAlreadyCoverCapture() {
        Payment p = captured("100");
        when(refundRepository.findByIdempotencyKey(anyString())).thenReturn(Optional.empty());
        when(paymentRepository.findByIdForUpdate(5L)).thenReturn(Optional.of(p));
        when(refundRepository.sumCompletedByPayment(5L)).thenReturn(new BigDecimal("95"));
        assertThatThrownBy(() -> service.refund(5L, new RefundRequest(new BigDecimal("10"), "x"), "rk-0002"))
                .isInstanceOf(InvalidPaymentStateException.class).hasMessageContaining("5.00");
    }

    @Test
    void nothingLeftToRefund() {
        Payment p = captured("100");
        p.registerRefund(new BigDecimal("100"));
        when(refundRepository.findByIdempotencyKey(anyString())).thenReturn(Optional.empty());
        when(paymentRepository.findByIdForUpdate(5L)).thenReturn(Optional.of(p));
        assertThatThrownBy(() -> service.refund(5L, new RefundRequest(null, "x"), "rk-0003"))
                .hasMessageContaining("Nothing left");
    }

    @Test
    void idempotentReplayAndConflict() {
        Payment p = TestData.withId(captured("100"), 5L);
        Refund existing = new Refund(p, new BigDecimal("10"), "x", "rk-0004");
        when(refundRepository.findByIdempotencyKey("rk-0004")).thenReturn(Optional.of(existing));

        assertThat(service.refund(5L, new RefundRequest(new BigDecimal("10.00"), "x"), "rk-0004").replayed()).isTrue();
        assertThatThrownBy(() -> service.refund(6L, new RefundRequest(null, "x"), "rk-0004"))
                .isInstanceOf(IdempotencyConflictException.class);
    }

    @Test
    void unknownPayment() {
        when(refundRepository.findByIdempotencyKey(anyString())).thenReturn(Optional.empty());
        when(paymentRepository.findByIdForUpdate(9L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.refund(9L, new RefundRequest(null, "x"), "rk-0005"))
                .isInstanceOf(ResourceNotFoundException.class);
        when(paymentRepository.existsById(9L)).thenReturn(false);
        assertThatThrownBy(() -> service.list(9L)).isInstanceOf(ResourceNotFoundException.class);
        when(refundRepository.findByIdAndPaymentId(1L, 9L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.get(9L, 1L)).isInstanceOf(ResourceNotFoundException.class);
    }
}
