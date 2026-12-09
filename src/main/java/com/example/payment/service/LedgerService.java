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

import com.example.payment.dto.LedgerTransactionResponse;
import com.example.payment.dto.PageResponse;
import com.example.payment.entity.LedgerTransaction;
import com.example.payment.entity.Payment;
import com.example.payment.entity.Refund;
import com.example.payment.entity.TransactionType;
import com.example.payment.exception.ResourceNotFoundException;
import com.example.payment.repository.LedgerTransactionRepository;
import java.math.BigDecimal;
import java.util.List;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Writes and reads the append-only ledger.
 *
 * <p><b>Transaction propagation {@code MANDATORY}</b> on {@link #record}: a ledger entry must be written in
 * the same transaction as the payment change it describes (both commit or both roll back). MANDATORY makes
 * Spring throw {@code IllegalTransactionStateException} if a caller forgets to start a transaction, instead
 * of silently committing the entry on its own.</p>
 */
@Service
@Transactional(readOnly = true)
public class LedgerService {

    private final LedgerTransactionRepository repository;

    /**
     * Constructor injection.
     *
     * @param repository ledger repository
     */
    public LedgerService(LedgerTransactionRepository repository) {
        this.repository = repository;
    }

    /**
     * Appends one entry. Must run inside an existing transaction.
     *
     * @param payment     payment
     * @param refund      refund for REFUND entries, else {@code null}
     * @param type        transaction type
     * @param amount      amount
     * @param description short description
     * @return the saved entry
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public LedgerTransaction record(Payment payment, Refund refund, TransactionType type, BigDecimal amount,
                                    String description) {
        return repository.save(new LedgerTransaction(payment, refund, type, amount, description));
    }

    /**
     * Ledger entries of one payment.
     *
     * @param paymentId payment id
     * @return entries in order
     */
    public List<LedgerTransactionResponse> forPayment(Long paymentId) {
        return repository.findByPaymentIdOrderByIdAsc(paymentId).stream().map(LedgerTransactionResponse::from).toList();
    }

    /**
     * Paged search.
     *
     * @param type     type filter or {@code null}
     * @param currency currency filter or {@code null}
     * @param pageable page, size and sort
     * @return one page
     */
    public PageResponse<LedgerTransactionResponse> search(TransactionType type, String currency, Pageable pageable) {
        return PageResponse.from(repository.search(type, currency, pageable), LedgerTransactionResponse::from);
    }

    /**
     * One entry.
     *
     * @param id entry id
     * @return the entry
     */
    public LedgerTransactionResponse get(Long id) {
        return repository.findById(id).map(LedgerTransactionResponse::from)
                .orElseThrow(() -> new ResourceNotFoundException("Ledger transaction " + id + " not found"));
    }

    /**
     * Newest entries (native query).
     *
     * @param limit how many
     * @return newest first
     */
    public List<LedgerTransactionResponse> latest(int limit) {
        return repository.findLatest(limit).stream().map(LedgerTransactionResponse::from).toList();
    }
}
