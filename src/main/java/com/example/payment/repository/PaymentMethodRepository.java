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

import com.example.payment.entity.PaymentMethod;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * Data access for {@link PaymentMethod}: derived queries over a nested property ({@code customer.id}),
 * a bulk UPDATE and a bulk DELETE with a subquery.
 */
public interface PaymentMethodRepository extends JpaRepository<PaymentMethod, Long> {

    /**
     * Derived query on a nested property: {@code CustomerId} resolves to {@code customer.id}.
     *
     * @param customerId customer id
     * @return the customer's payment methods by id
     */
    List<PaymentMethod> findByCustomerIdOrderByIdAsc(Long customerId);

    /**
     * Derived query with two conditions, so one customer can never read another customer's method.
     *
     * @param id         payment method id
     * @param customerId customer id
     * @return the payment method, if it belongs to that customer
     */
    Optional<PaymentMethod> findByIdAndCustomerId(Long id, Long customerId);

    /**
     * Derived existence check.
     *
     * @param token vault token
     * @return whether the token is already registered
     */
    boolean existsByToken(String token);

    /**
     * <b>Bulk UPDATE</b>: makes every other method of the customer non-default, so at most one stays default.
     *
     * <p>Only {@code flushAutomatically} is set here, not {@code clearAutomatically}: clearing would detach
     * the customer that {@code PaymentMethodService} loaded with {@code OPTIMISTIC_FORCE_INCREMENT}, and its
     * version increment would be lost. The service never reads the other methods again in the same
     * transaction, so their stale in-memory copies do no harm.</p>
     *
     * @param customerId customer id
     * @param keepId     the method that stays default
     * @return number of rows changed
     */
    @Modifying(flushAutomatically = true)
    @Query("""
            update PaymentMethod pm set pm.defaultMethod = false, pm.version = pm.version + 1
             where pm.customer.id = :customerId and pm.id <> :keepId and pm.defaultMethod = true
            """)
    int clearOtherDefaults(@Param("customerId") Long customerId, @Param("keepId") Long keepId);

    /**
     * <b>Bulk DELETE with a {@code not exists} subquery</b>: removes the customer's expired cards that no
     * payment refers to (deleting a referenced row would violate the foreign key).
     *
     * @param customerId customer id
     * @param year       current year
     * @param month      current month (1-12)
     * @return number of rows deleted
     */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            delete from PaymentMethod pm
             where pm.customer.id = :customerId
               and (pm.expiryYear < :year or (pm.expiryYear = :year and pm.expiryMonth < :month))
               and not exists (select p.id from Payment p where p.paymentMethod = pm)
            """)
    int deleteExpiredUnused(@Param("customerId") Long customerId, @Param("year") int year,
                            @Param("month") int month);
}
