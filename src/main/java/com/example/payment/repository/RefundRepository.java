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

import com.example.payment.dto.RefundSummaryReport;
import com.example.payment.entity.Refund;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * Data access for {@link Refund}: derived queries, a scalar aggregate with {@code coalesce}, and a
 * two-level join report.
 */
public interface RefundRepository extends JpaRepository<Refund, Long> {

    /**
     * Derived query over a nested property.
     *
     * @param paymentId payment id
     * @return the payment's refunds by id
     */
    List<Refund> findByPaymentIdOrderByIdAsc(Long paymentId);

    /**
     * Derived query with two conditions.
     *
     * @param id        refund id
     * @param paymentId payment id
     * @return the refund, if it belongs to that payment
     */
    Optional<Refund> findByIdAndPaymentId(Long id, Long paymentId);

    /**
     * Derived query used for idempotent refunds.
     *
     * @param idempotencyKey client key
     * @return the refund created with that key, if any
     */
    Optional<Refund> findByIdempotencyKey(String idempotencyKey);

    /**
     * <b>Scalar aggregate</b>: total of COMPLETED refunds of a payment; {@code coalesce} turns the
     * {@code null} that {@code sum} returns for no rows into 0.
     *
     * @param paymentId payment id
     * @return sum of completed refunds
     */
    @Query("""
            select coalesce(sum(r.amount), 0) from Refund r
            where r.payment.id = :paymentId and r.status = com.example.payment.entity.RefundStatus.COMPLETED
            """)
    BigDecimal sumCompletedByPayment(@Param("paymentId") Long paymentId);

    /**
     * <b>Join across two associations</b> ({@code Refund -> Payment -> Merchant}) with {@code GROUP BY},
     * {@code HAVING} and a {@code select new} DTO.
     *
     * @param minRefunds only merchants with at least this many completed refunds
     * @return report rows, largest refund total first
     */
    @Query("""
            select new com.example.payment.dto.RefundSummaryReport(m.id, m.name, r.currency, count(r), sum(r.amount))
            from Refund r join r.payment p join p.merchant m
            where r.status = com.example.payment.entity.RefundStatus.COMPLETED
            group by m.id, m.name, r.currency
            having count(r) >= :minRefunds
            order by sum(r.amount) desc
            """)
    List<RefundSummaryReport> summarizeByMerchant(@Param("minRefunds") long minRefunds);
}
