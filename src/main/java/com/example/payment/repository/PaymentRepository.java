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

import com.example.payment.dto.PaymentStatusSummary;
import com.example.payment.entity.Payment;
import com.example.payment.entity.PaymentStatus;
import jakarta.persistence.LockModeType;
import jakarta.persistence.QueryHint;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.QueryHints;
import org.springframework.data.repository.query.Param;

/**
 * Data access for {@link Payment}: the richest repository of the project.
 *
 * <table>
 *   <caption>Query techniques in this repository</caption>
 *   <tr><th>Technique</th><th>Method</th></tr>
 *   <tr><td>derived query</td><td>{@link #findByIdempotencyKey}, {@link #existsByCustomerId}</td></tr>
 *   <tr><td>{@code @NamedQuery} on the entity</td><td>{@link #findByPaymentRef}, {@link #countByStatus}</td></tr>
 *   <tr><td>multiple fetch joins</td><td>{@link #findDetailedById}</td></tr>
 *   <tr><td>optional filters + paging + {@code countQuery}</td><td>{@link #search}</td></tr>
 *   <tr><td>dynamic {@link Sort} parameter</td><td>{@link #findByCustomer}</td></tr>
 *   <tr><td>{@code PESSIMISTIC_WRITE} lock + lock timeout hint</td><td>{@link #findByIdForUpdate}</td></tr>
 *   <tr><td>{@code GROUP BY} + {@code select new}</td><td>{@link #summarizeByStatus}</td></tr>
 *   <tr><td>correlated scalar subquery with {@code avg}</td><td>{@link #findAboveMerchantAverage}</td></tr>
 *   <tr><td>scalar projection</td><td>{@link #findIdsReadyForSettlement}</td></tr>
 *   <tr><td>{@code @Modifying} bulk UPDATE</td><td>{@link #markSettled}, {@link #expireStaleInitiated}</td></tr>
 *   <tr><td>{@code @Modifying} bulk DELETE with {@code not exists}</td><td>{@link #purgeClosedPayments}</td></tr>
 *   <tr><td>native SQL + interface projection</td><td>{@link #dailyVolumeByMerchant}</td></tr>
 * </table>
 */
public interface PaymentRepository extends JpaRepository<Payment, Long> {

    /**
     * Derived query used for idempotent creates.
     *
     * @param idempotencyKey client key
     * @return the payment created with that key, if any
     */
    Optional<Payment> findByIdempotencyKey(String idempotencyKey);

    /**
     * Runs {@code @NamedQuery Payment.findByPaymentRef} (with fetch joins), because a named query with the
     * name {@code Payment.findByPaymentRef} exists.
     *
     * @param paymentRef public reference
     * @return the payment with customer, merchant and payment method loaded
     */
    Optional<Payment> findByPaymentRef(@Param("paymentRef") String paymentRef);

    /**
     * Runs {@code @NamedQuery Payment.countByStatus}.
     *
     * @param status status
     * @return number of payments in that status
     */
    long countByStatus(@Param("status") PaymentStatus status);

    /**
     * Derived existence check on a nested property.
     *
     * @param customerId customer id
     * @return whether the customer has payments
     */
    boolean existsByCustomerId(Long customerId);

    /**
     * Derived existence check on a nested property.
     *
     * @param merchantId merchant id
     * @return whether the merchant has payments
     */
    boolean existsByMerchantId(Long merchantId);

    /**
     * Derived existence check on a nested property.
     *
     * @param paymentMethodId payment method id
     * @return whether any payment used it
     */
    boolean existsByPaymentMethodId(Long paymentMethodId);

    /**
     * <b>Three fetch joins</b>: one SELECT returns the payment with its customer, merchant and payment method,
     * so mapping it to a DTO triggers no further queries.
     *
     * @param id payment id
     * @return the fully loaded payment
     */
    @Query("""
            select p from Payment p
              join fetch p.customer join fetch p.merchant join fetch p.paymentMethod
            where p.id = :id
            """)
    Optional<Payment> findDetailedById(@Param("id") Long id);

    /**
     * <b>Search with eight optional filters, paging and sorting.</b> The value query uses fetch joins; a
     * fetch join cannot be counted, so a separate {@code countQuery} without them is required.
     *
     * <p>The time filters are written {@code cast(:fromTime as Instant) is null}: PostgreSQL cannot work out the
     * type of a {@code null} parameter that is only tested with {@code is null} ("could not determine data type of
     * parameter"), so the cast tells it. H2 does not need it, but the query must run on both databases.</p>
     *
     * @param status     status or {@code null}
     * @param customerId customer id or {@code null}
     * @param merchantId merchant id or {@code null}
     * @param currency   currency or {@code null}
     * @param minAmount  minimum amount or {@code null}
     * @param maxAmount  maximum amount or {@code null}
     * @param from       created at or after, or {@code null}
     * @param to         created before, or {@code null}
     * @param pageable   page, size and sort
     * @return one page of payments
     */
    @Query(value = """
            select p from Payment p
              join fetch p.customer c join fetch p.merchant m join fetch p.paymentMethod
            where (:status is null or p.status = :status)
              and (:customerId is null or c.id = :customerId)
              and (:merchantId is null or m.id = :merchantId)
              and (:currency is null or p.currency = :currency)
              and (:minAmount is null or p.amount >= :minAmount)
              and (:maxAmount is null or p.amount <= :maxAmount)
              and (cast(:fromTime as Instant) is null or p.createdAt >= :fromTime)
              and (cast(:toTime as Instant) is null or p.createdAt < :toTime)
            """,
            countQuery = """
            select count(p) from Payment p
            where (:status is null or p.status = :status)
              and (:customerId is null or p.customer.id = :customerId)
              and (:merchantId is null or p.merchant.id = :merchantId)
              and (:currency is null or p.currency = :currency)
              and (:minAmount is null or p.amount >= :minAmount)
              and (:maxAmount is null or p.amount <= :maxAmount)
              and (cast(:fromTime as Instant) is null or p.createdAt >= :fromTime)
              and (cast(:toTime as Instant) is null or p.createdAt < :toTime)
            """)
    Page<Payment> search(@Param("status") PaymentStatus status, @Param("customerId") Long customerId,
                         @Param("merchantId") Long merchantId, @Param("currency") String currency,
                         @Param("minAmount") BigDecimal minAmount, @Param("maxAmount") BigDecimal maxAmount,
                         @Param("fromTime") Instant from, @Param("toTime") Instant to, Pageable pageable);

    /**
     * <b>Dynamic sorting</b>: Spring appends an {@code ORDER BY} built from the {@link Sort} argument, so the
     * caller decides the order at run time without string concatenation (no JPQL injection).
     *
     * @param customerId customer id
     * @param sort       sort order, e.g. {@code Sort.by(DESC, "amount")}
     * @return the customer's payments
     */
    @Query("""
            select p from Payment p
              join fetch p.customer join fetch p.merchant join fetch p.paymentMethod
            where p.customer.id = :customerId
            """)
    List<Payment> findByCustomer(@Param("customerId") Long customerId, Sort sort);

    /**
     * <b>Pessimistic write lock</b> ({@code SELECT ... FOR UPDATE}): other transactions that want to lock or
     * update the same row wait until this transaction ends. Used for capture and refund, where two
     * concurrent requests must not both take or return the same money. The hint limits the wait to 3 s; on
     * timeout Spring throws {@code PessimisticLockingFailureException} (mapped to 409).
     *
     * @param id payment id
     * @return the locked payment
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @QueryHints(@QueryHint(name = "jakarta.persistence.lock.timeout", value = "3000"))
    @Query("select p from Payment p where p.id = :id")
    Optional<Payment> findByIdForUpdate(@Param("id") Long id);

    /**
     * <b>Aggregate with {@code GROUP BY}</b> on two columns and a {@code select new} DTO.
     *
     * @return one row per status and currency
     */
    @Query("""
            select new com.example.payment.dto.PaymentStatusSummary(p.status, p.currency, count(p), sum(p.amount))
            from Payment p
            group by p.status, p.currency
            order by p.status, p.currency
            """)
    List<PaymentStatusSummary> summarizeByStatus();

    /**
     * <b>Correlated scalar subquery</b>: payments larger than the average payment of the same merchant in
     * the same currency.
     *
     * @return matching payments, largest first
     */
    @Query("""
            select p from Payment p
              join fetch p.merchant join fetch p.customer join fetch p.paymentMethod
            where p.amount > (select avg(p2.amount) from Payment p2
                              where p2.merchant = p.merchant and p2.currency = p.currency)
            order by p.amount desc
            """)
    List<Payment> findAboveMerchantAverage();

    /**
     * <b>Scalar projection</b>: selects only the ids of CAPTURED payments captured before the cutoff.
     *
     * @param cutoff capture time limit
     * @return payment ids
     */
    @Query("""
            select p.id from Payment p
            where p.status = com.example.payment.entity.PaymentStatus.CAPTURED and p.capturedAt < :cutoff
            order by p.id
            """)
    List<Long> findIdsReadyForSettlement(@Param("cutoff") Instant cutoff);

    /**
     * <b>Bulk UPDATE</b> of the settlement batch. The {@code status = CAPTURED} condition makes it safe to
     * run twice. Version and audit columns are maintained by hand (bulk statements bypass Hibernate).
     *
     * @param ids      payments to settle
     * @param now      settlement time
     * @param operator value for {@code last_modified_by}
     * @return number of rows updated
     */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            update Payment p
               set p.status = com.example.payment.entity.PaymentStatus.SETTLED, p.settledAt = :now,
                   p.updatedAt = :now, p.lastModifiedBy = :operator, p.version = p.version + 1
             where p.id in :ids and p.status = com.example.payment.entity.PaymentStatus.CAPTURED
            """)
    int markSettled(@Param("ids") Collection<Long> ids, @Param("now") Instant now,
                    @Param("operator") String operator);

    /**
     * <b>Bulk UPDATE</b>: payments still INITIATED after the cutoff are marked FAILED (expired).
     *
     * @param cutoff   created before this time
     * @param now      update time
     * @param operator value for {@code last_modified_by}
     * @return number of rows updated
     */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            update Payment p
               set p.status = com.example.payment.entity.PaymentStatus.FAILED,
                   p.failureReason = 'Expired: not authorized in time',
                   p.updatedAt = :now, p.lastModifiedBy = :operator, p.version = p.version + 1
             where p.status = com.example.payment.entity.PaymentStatus.INITIATED and p.createdAt < :cutoff
            """)
    int expireStaleInitiated(@Param("cutoff") Instant cutoff, @Param("now") Instant now,
                             @Param("operator") String operator);

    /**
     * <b>Bulk DELETE with two {@code not exists} subqueries</b>: removes FAILED or CANCELLED payments last
     * changed before the cutoff, but only those with no ledger entries or refunds (the audit trail is kept).
     *
     * @param cutoff last update before this time
     * @return number of rows deleted
     */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            delete from Payment p
             where p.status in (com.example.payment.entity.PaymentStatus.FAILED,
                                com.example.payment.entity.PaymentStatus.CANCELLED)
               and p.updatedAt < :cutoff
               and not exists (select t.id from LedgerTransaction t where t.payment = p)
               and not exists (select r.id from Refund r where r.payment = p)
            """)
    int purgeClosedPayments(@Param("cutoff") Instant cutoff);

    /**
     * <b>Native SQL</b> (for contrast with JPQL): uses table and column names, not entity names, and a
     * database function ({@code CAST(... AS DATE)}). Native queries are not portable and not checked at
     * start-up, so prefer JPQL unless you need SQL-only features. Results map to an interface projection
     * through the quoted column aliases.
     *
     * @param merchantId merchant id
     * @return payment count and volume per day and currency
     */
    @Query(value = """
            SELECT CAST(p.created_at AS DATE) AS "day", p.currency AS "currency",
                   COUNT(*) AS "paymentCount", SUM(p.amount) AS "totalAmount"
            FROM payment p
            WHERE p.merchant_id = :merchantId
            GROUP BY CAST(p.created_at AS DATE), p.currency
            ORDER BY 1, 2
            """, nativeQuery = true)
    List<DailyVolumeView> dailyVolumeByMerchant(@Param("merchantId") Long merchantId);
}
