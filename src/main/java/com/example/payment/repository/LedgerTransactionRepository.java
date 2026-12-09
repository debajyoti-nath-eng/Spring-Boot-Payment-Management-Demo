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
package com.example.payment.repository;

import com.example.payment.entity.LedgerTransaction;
import com.example.payment.entity.TransactionType;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * Data access for the append-only {@link LedgerTransaction} table: a derived query, a paged JPQL query
 * whose count query Spring derives automatically, {@code CASE} expressions inside aggregates, and a native
 * query with {@code LIMIT}.
 */
public interface LedgerTransactionRepository extends JpaRepository<LedgerTransaction, Long> {

    /**
     * Derived query over a nested property.
     *
     * @param paymentId payment id
     * @return the payment's ledger entries in order
     */
    List<LedgerTransaction> findByPaymentIdOrderByIdAsc(Long paymentId);

    /**
     * Paged JPQL search. No {@code countQuery} is given, so Spring derives
     * {@code select count(t) from LedgerTransaction t where ...} itself (possible because there is no fetch join).
     *
     * @param type     transaction type or {@code null}
     * @param currency currency or {@code null}
     * @param pageable page, size and sort
     * @return one page of ledger entries
     */
    @Query("""
            select t from LedgerTransaction t
            where (:type is null or t.type = :type) and (:currency is null or t.currency = :currency)
            """)
    Page<LedgerTransaction> search(@Param("type") TransactionType type, @Param("currency") String currency,
                                   Pageable pageable);

    /**
     * <b>Conditional aggregation</b>: {@code sum(case when ... then ... else ... end)} computes several
     * totals in one pass; the aliases map to {@link LedgerBalanceView}.
     *
     * @return one balance row per merchant and currency
     */
    @Query("""
            select m.id as merchantId, m.name as merchantName, t.currency as currency,
                   sum(case when t.type = com.example.payment.entity.TransactionType.CAPTURE
                            then t.amount else 0 end) as capturedTotal,
                   sum(case when t.type = com.example.payment.entity.TransactionType.REFUND
                            then t.amount else 0 end) as refundedTotal,
                   sum(case when t.type = com.example.payment.entity.TransactionType.CAPTURE then t.amount
                            when t.type = com.example.payment.entity.TransactionType.REFUND then -t.amount
                            else 0 end) as netBalance
            from LedgerTransaction t join t.payment p join p.merchant m
            group by m.id, m.name, t.currency
            order by m.id, t.currency
            """)
    List<LedgerBalanceView> merchantBalances();

    /**
     * <b>Native SQL returning entities</b>: the latest N ledger rows using {@code LIMIT} (supported by H2 and
     * PostgreSQL). The parameter is bound, never concatenated.
     *
     * @param limit maximum number of rows
     * @return newest entries first
     */
    @Query(value = "SELECT * FROM ledger_transaction ORDER BY id DESC LIMIT :limit", nativeQuery = true)
    List<LedgerTransaction> findLatest(@Param("limit") int limit);
}
