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

import com.example.payment.entity.MerchantStatus;

/**
 * <b>Interface-based projection</b>: Spring Data implements this interface with a proxy backed by the query
 * result, so only the selected columns are read, not whole entities. Each getter matches a JPQL alias
 * ({@code m.name as name}).
 */
public interface MerchantSummaryView {

    /**
     * Returns merchant id.
     *
     * @return merchant id
     */
    Long getId();

    /**
     * Returns merchant code.
     *
     * @return merchant code
     */
    String getMerchantCode();

    /**
     * Returns merchant name.
     *
     * @return merchant name
     */
    String getName();

    /**
     * Returns country code.
     *
     * @return country code
     */
    String getCountryCode();

    /**
     * Returns merchant status.
     *
     * @return merchant status
     */
    MerchantStatus getStatus();
}
