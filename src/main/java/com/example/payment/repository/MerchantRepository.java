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

import com.example.payment.dto.MerchantRevenueReport;
import com.example.payment.entity.Merchant;
import com.example.payment.entity.MerchantStatus;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * Data access for {@link Merchant}: derived queries, a {@code @NamedQuery}, an interface projection with
 * paging, and a reporting query with {@code join}, {@code GROUP BY}, {@code HAVING} and {@code select new}.
 */
public interface MerchantRepository extends JpaRepository<Merchant, Long> {

    /**
     * Derived query by business key.
     *
     * @param merchantCode merchant code
     * @return the merchant, if any
     */
    Optional<Merchant> findByMerchantCode(String merchantCode);

    /**
     * Derived existence check.
     *
     * @param merchantCode merchant code
     * @return whether it is taken
     */
    boolean existsByMerchantCode(String merchantCode);

    /**
     * Runs the JPA <b>{@code @NamedQuery}</b> {@code Merchant.findActiveByCountry} declared on the entity:
     * Spring Data looks for a named query called {@code <Entity>.<methodName>} before deriving one from the
     * method name.
     *
     * @param countryCode ISO-3166 alpha-2 country code
     * @return active merchants in that country, by name
     */
    List<Merchant> findActiveByCountry(@Param("countryCode") String countryCode);

    /**
     * <b>Interface projection + paging</b>: selects five columns only; each alias maps to a getter of
     * {@link MerchantSummaryView}. The explicit {@code countQuery} keeps the count simple.
     *
     * @param status   status filter or {@code null}
     * @param pageable page, size and sort
     * @return one page of summaries
     */
    @Query(value = """
            select m.id as id, m.merchantCode as merchantCode, m.name as name,
                   m.countryCode as countryCode, m.status as status
            from Merchant m
            where (:status is null or m.status = :status)
            """,
            countQuery = "select count(m) from Merchant m where (:status is null or m.status = :status)")
    Page<MerchantSummaryView> findSummaries(@Param("status") MerchantStatus status, Pageable pageable);

    /**
     * <b>Revenue report</b>: inner join from Payment to Merchant, filter on an enum list written as JPQL
     * literals, a half-open time range, aggregates ({@code count}, {@code sum}, arithmetic on sums),
     * {@code HAVING} and a {@code select new} DTO.
     *
     * @param from        inclusive start
     * @param to          exclusive end
     * @param minPayments only merchants with at least this many payments
     * @return report rows, highest captured total first
     */
    @Query("""
            select new com.example.payment.dto.MerchantRevenueReport(
                   m.id, m.merchantCode, m.name, p.currency, count(p),
                   sum(p.capturedAmount), sum(p.refundedAmount), sum(p.capturedAmount) - sum(p.refundedAmount))
            from Payment p join p.merchant m
            where p.status in (com.example.payment.entity.PaymentStatus.CAPTURED,
                               com.example.payment.entity.PaymentStatus.SETTLED)
              and p.createdAt >= :fromTime and p.createdAt < :toTime
            group by m.id, m.merchantCode, m.name, p.currency
            having count(p) >= :minPayments
            order by sum(p.capturedAmount) desc
            """)
    List<MerchantRevenueReport> revenueReport(@Param("fromTime") Instant from, @Param("toTime") Instant to,
                                              @Param("minPayments") long minPayments);
}
