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
package com.example.payment.controller;

import com.example.payment.exception.InvalidRequestException;
import java.util.Set;
import org.springframework.data.domain.Sort;

/**
 * Rejects {@code ?sort=} properties that are not explicitly allowed.
 *
 * <p>Spring Data appends {@code ORDER BY} clauses to {@code @Query} JPQL without checking them, so an
 * unknown property would surface as a 500 error from Hibernate. Checking against a whitelist turns it into
 * a clear 400 and also stops clients from sorting by columns that are not indexed or not meant to be
 * public. The sort values are never concatenated into the query (Spring binds them safely).</p>
 */
final class SortWhitelist {

    private SortWhitelist() {
    }

    /**
     * Validates every order of a sort.
     *
     * @param sort    requested sort
     * @param allowed allowed property names
     * @throws InvalidRequestException if any property is not allowed
     */
    static void check(Sort sort, Set<String> allowed) {
        for (Sort.Order order : sort) {
            if (!allowed.contains(order.getProperty())) {
                throw new InvalidRequestException("Cannot sort by '" + order.getProperty() + "'; allowed: "
                        + allowed.stream().sorted().toList());
            }
        }
    }
}
