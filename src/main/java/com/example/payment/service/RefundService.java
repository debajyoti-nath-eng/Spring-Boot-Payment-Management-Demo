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

import com.example.payment.dto.RefundRequest;
import com.example.payment.dto.RefundResponse;
import com.example.payment.entity.Payment;
import com.example.payment.entity.Refund;
import com.example.payment.entity.TransactionType;
import com.example.payment.exception.IdempotencyConflictException;
import com.example.payment.exception.InvalidPaymentStateException;
import com.example.payment.exception.ResourceNotFoundException;
import com.example.payment.repository.PaymentRepository;
import com.example.payment.repository.RefundRepository;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Full and partial refunds.
 *
 * <p><b>{@code @Transactional(isolation = REPEATABLE_READ)}</b>: the refund reads the payment and the sum
 * of earlier refunds, then writes. REPEATABLE_READ guarantees the rows read do not change underneath the
 * transaction; together with the pessimistic lock on the payment row this prevents two concurrent refunds
 * from both passing the "not more than captured" check.</p>
 */
@Service
@Transactional(readOnly = true)
public class RefundService {

    private static final Logger log = LoggerFactory.getLogger(RefundService.class);

    private final RefundRepository refundRepository;
    private final PaymentRepository paymentRepository;
    private final LedgerService ledgerService;

    /**
     * Result of {@link #refund}.
     *
     * @param refund   the refund
     * @param replayed {@code true} if an earlier request with the same Idempotency-Key created it
     */
    public record RefundResult(RefundResponse refund, boolean replayed) {
    }

    /**
     * Constructor injection.
     *
     * @param refundRepository  refund repository
     * @param paymentRepository payment repository
     * @param ledgerService     ledger writer
     */
    public RefundService(RefundRepository refundRepository, PaymentRepository paymentRepository,
                         LedgerService ledgerService) {
        this.refundRepository = refundRepository;
        this.paymentRepository = paymentRepository;
        this.ledgerService = ledgerService;
    }

    /**
     * Refunds a CAPTURED or SETTLED payment, idempotently.
     *
     * @param paymentId      payment id
     * @param request        amount (optional = everything refundable) and reason
     * @param idempotencyKey value of the {@code Idempotency-Key} header
     * @return the refund and whether it was replayed
     */
    @Transactional(isolation = Isolation.REPEATABLE_READ, propagation = Propagation.REQUIRED)
    public RefundResult refund(Long paymentId, RefundRequest request, String idempotencyKey) {
        Optional<Refund> existing = refundRepository.findByIdempotencyKey(idempotencyKey);
        if (existing.isPresent()) {
            Refund r = existing.get();
            boolean same = r.getPayment().getId().equals(paymentId)
                    && (request.amount() == null || r.getAmount().compareTo(request.amount()) == 0);
            if (!same) {
                throw new IdempotencyConflictException("Idempotency-Key was already used for a different refund");
            }
            return new RefundResult(RefundResponse.from(r), true);
        }
        Payment payment = paymentRepository.findByIdForUpdate(paymentId)
                .orElseThrow(() -> new ResourceNotFoundException("Payment " + paymentId + " not found"));
        BigDecimal amount = request.amount() != null ? request.amount() : payment.getRefundableAmount();
        if (amount.signum() <= 0) {
            throw new InvalidPaymentStateException("Nothing left to refund on payment " + paymentId);
        }
        // Defence in depth: recompute from the refund rows instead of trusting the denormalised column.
        BigDecimal alreadyRefunded = refundRepository.sumCompletedByPayment(paymentId);
        if (alreadyRefunded.add(amount).compareTo(payment.getCapturedAmount()) > 0) {
            throw new InvalidPaymentStateException("Refund amount " + amount + " exceeds the refundable amount "
                    + payment.getCapturedAmount().subtract(alreadyRefunded));
        }
        payment.registerRefund(amount);
        Refund refund = new Refund(payment, amount, request.reason(), idempotencyKey);
        refund.complete();
        refundRepository.save(refund);
        ledgerService.record(payment, refund, TransactionType.REFUND, amount, "Refund " + refund.getRefundRef());
        refundRepository.flush();
        log.info("Refunded {} {} on payment {}", amount, payment.getCurrency(), payment.getPaymentRef());
        return new RefundResult(RefundResponse.from(refund), false);
    }

    /**
     * Refunds of a payment.
     *
     * @param paymentId payment id
     * @return refunds by id
     */
    public List<RefundResponse> list(Long paymentId) {
        if (!paymentRepository.existsById(paymentId)) {
            throw new ResourceNotFoundException("Payment " + paymentId + " not found");
        }
        return refundRepository.findByPaymentIdOrderByIdAsc(paymentId).stream().map(RefundResponse::from).toList();
    }

    /**
     * One refund of a payment.
     *
     * @param paymentId payment id
     * @param refundId  refund id
     * @return the refund
     */
    public RefundResponse get(Long paymentId, Long refundId) {
        return refundRepository.findByIdAndPaymentId(refundId, paymentId).map(RefundResponse::from)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Refund " + refundId + " not found for payment " + paymentId));
    }
}
