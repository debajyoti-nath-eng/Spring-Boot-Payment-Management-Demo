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

/**
 * Interface projection for the merchant balance report (JPQL {@code CASE} expressions inside {@code SUM}).
 */
public interface LedgerBalanceView {

    /**
     * Returns merchant id.
     *
     * @return merchant id
     */
    Long getMerchantId();

    /**
     * Returns merchant name.
     *
     * @return merchant name
     */
    String getMerchantName();

    /**
     * Returns currency.
     *
     * @return currency
     */
    String getCurrency();

    /**
     * Returns sum of CAPTURE entries.
     *
     * @return sum of CAPTURE entries
     */
    BigDecimal getCapturedTotal();

    /**
     * Returns sum of REFUND entries.
     *
     * @return sum of REFUND entries
     */
    BigDecimal getRefundedTotal();

    /**
     * Returns captures minus refunds.
     *
     * @return captures minus refunds
     */
    BigDecimal getNetBalance();
}
