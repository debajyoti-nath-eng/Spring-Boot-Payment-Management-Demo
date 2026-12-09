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

import com.example.payment.dto.CustomerSpendReport;
import com.example.payment.entity.Customer;
import com.example.payment.entity.CustomerStatus;
import com.example.payment.entity.PaymentStatus;
import jakarta.persistence.LockModeType;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * Data access for {@link Customer}.
 *
 * <p><b>Spring Data JPA:</b> extending {@link JpaRepository} gives CRUD methods ({@code save},
 * {@code findById}, {@code findAll(Pageable)}, {@code delete} ...) with no code. Spring generates the
 * implementation at start-up.</p>
 *
 * <p>Query styles shown here:</p>
 * <ul>
 *   <li><b>derived queries</b>: the JPQL is derived from the method name ({@link #existsByEmailIgnoreCase});</li>
 *   <li><b>{@code @Query} JPQL with named parameters</b> ({@code :status}, bound by {@code @Param}) and
 *       optional filters written as {@code (:p is null or ...)} ({@link #search});</li>
 *   <li><b>{@code countQuery}</b> for paging: Spring runs it to compute the total number of rows;</li>
 *   <li><b>{@code left join fetch}</b> to load a collection in the same SELECT (avoids the N+1 problem);</li>
 *   <li><b>{@code not exists} subquery</b>;</li>
 *   <li><b>{@code select new} DTO projection with {@code GROUP BY} / {@code HAVING}</b>;</li>
 *   <li><b>{@code @Modifying} bulk UPDATE</b>;</li>
 *   <li><b>{@code @Lock(OPTIMISTIC_FORCE_INCREMENT)}</b>.</li>
 * </ul>
 */
public interface CustomerRepository extends JpaRepository<Customer, Long> {

    /**
     * Derived query: {@code select count(c) > 0 from Customer c where lower(c.email) = lower(?1)}.
     *
     * @param email e-mail address
     * @return whether a customer uses it
     */
    boolean existsByEmailIgnoreCase(String email);

    /**
     * Derived query with two conditions: used on update to allow a customer to keep their own e-mail.
     *
     * @param email e-mail address
     * @param id    the customer being updated
     * @return whether another customer uses it
     */
    boolean existsByEmailIgnoreCaseAndIdNot(String email, Long id);

    /**
     * Derived query returning an {@link Optional}.
     *
     * @param email e-mail address
     * @return the customer, if any
     */
    Optional<Customer> findByEmailIgnoreCase(String email);

    /**
     * Search with optional filters. A {@code null} parameter disables its condition, so one query serves
     * every combination of filters. Sorting comes from the {@link Pageable}.
     *
     * <p>{@code cast(:text as String)} is there for PostgreSQL: a {@code null} parameter has no type of its own
     * there, and the driver would bind it as {@code bytea} ("function lower(bytea) does not exist").</p>
     *
     * @param status   status filter or {@code null}
     * @param country  country filter or {@code null}
     * @param text     case-insensitive text matched against name and e-mail, or {@code null}
     * @param pageable page, size and sort
     * @return one page of customers
     */
    @Query(value = """
            select c from Customer c
            where (:status is null or c.status = :status)
              and (:country is null or c.countryCode = :country)
              and (cast(:text as String) is null
                   or lower(c.fullName) like concat('%', lower(cast(:text as String)), '%')
                   or lower(c.email) like concat('%', lower(cast(:text as String)), '%'))
            """,
            countQuery = """
            select count(c) from Customer c
            where (:status is null or c.status = :status)
              and (:country is null or c.countryCode = :country)
              and (cast(:text as String) is null
                   or lower(c.fullName) like concat('%', lower(cast(:text as String)), '%')
                   or lower(c.email) like concat('%', lower(cast(:text as String)), '%'))
            """)
    Page<Customer> search(@Param("status") CustomerStatus status, @Param("country") String country,
                          @Param("text") String text, Pageable pageable);

    /**
     * <b>Fetch join</b>: loads the customer and all its payment methods in one SQL statement.
     * {@code distinct} removes the duplicate parent rows the join produces.
     *
     * @param id customer id
     * @return the customer with an initialised {@code paymentMethods} collection
     */
    @Query("select distinct c from Customer c left join fetch c.paymentMethods where c.id = :id")
    Optional<Customer> findWithPaymentMethodsById(@Param("id") Long id);

    /**
     * <b>Correlated {@code not exists} subquery</b>: customers who never made a payment.
     *
     * @return customers without payments, by id
     */
    @Query("""
            select c from Customer c
            where not exists (select p.id from Payment p where p.customer = c)
            order by c.id
            """)
    List<Customer> findCustomersWithoutPayments();

    /**
     * <b>Aggregate report</b>: captured spend per customer and currency. Shows {@code join},
     * {@code GROUP BY}, {@code HAVING} on an aggregate, ordering by an aggregate, an {@code in} list parameter
     * and a {@code select new} constructor expression that builds DTOs directly.
     *
     * @param statuses payment statuses to include (e.g. CAPTURED, SETTLED)
     * @param minTotal only customers whose total is at least this
     * @return report rows, biggest spenders first
     */
    @Query("""
            select new com.example.payment.dto.CustomerSpendReport(
                   c.id, c.fullName, p.currency, count(p), sum(p.capturedAmount))
            from Payment p join p.customer c
            where p.status in :statuses
            group by c.id, c.fullName, p.currency
            having sum(p.capturedAmount) >= :minTotal
            order by sum(p.capturedAmount) desc
            """)
    List<CustomerSpendReport> findTopSpenders(@Param("statuses") Collection<PaymentStatus> statuses,
                                              @Param("minTotal") BigDecimal minTotal);

    /**
     * <b>Bulk JPQL UPDATE</b> ({@code @Modifying}). One SQL statement changes many rows without loading them.
     *
     * <p>Important: bulk statements bypass the persistence context, entity listeners and {@code @Version}.
     * That is why this query increments {@code version} and sets the audit columns itself, and why
     * {@code clearAutomatically = true} discards stale entities from the persistence context afterwards
     * ({@code flushAutomatically = true} first writes any pending changes).</p>
     *
     * @param ids      customer ids
     * @param status   new status
     * @param now      timestamp for {@code updated_at}
     * @param operator value for {@code last_modified_by}
     * @return number of rows updated
     */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            update Customer c
               set c.status = :status, c.version = c.version + 1, c.updatedAt = :now, c.lastModifiedBy = :operator
             where c.id in :ids and c.status <> :status
            """)
    int bulkUpdateStatus(@Param("ids") Collection<Long> ids, @Param("status") CustomerStatus status,
                         @Param("now") Instant now, @Param("operator") String operator);

    /**
     * <b>{@code OPTIMISTIC_FORCE_INCREMENT}</b>: loads the customer and increments its {@code version} at
     * commit even if no customer column changed. Used when a payment method is added or removed: the
     * customer's row is untouched, but its representation (with payment methods) changed, so its ETag must
     * change too, and a concurrent change to the same customer fails with an optimistic-lock error.
     *
     * @param id customer id
     * @return the customer
     */
    @Lock(LockModeType.OPTIMISTIC_FORCE_INCREMENT)
    @Query("select c from Customer c where c.id = :id")
    Optional<Customer> findByIdForceIncrement(@Param("id") Long id);
}
