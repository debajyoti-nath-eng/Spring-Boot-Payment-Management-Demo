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

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Interface projection for the <b>native SQL</b> daily-volume query. Column aliases in the SQL
 * ({@code AS "paymentCount"}) are matched to the getters; Spring converts the JDBC date to {@link LocalDate}.
 */
public interface DailyVolumeView {

    /**
     * Returns calendar day (UTC).
     *
     * @return calendar day (UTC)
     */
    LocalDate getDay();

    /**
     * Returns currency.
     *
     * @return currency
     */
    String getCurrency();

    /**
     * Returns number of payments that day.
     *
     * @return number of payments that day
     */
    Long getPaymentCount();

    /**
     * Returns sum of the payment amounts that day.
     *
     * @return sum of the payment amounts that day
     */
    BigDecimal getTotalAmount();
}
