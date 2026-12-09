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
package com.example.payment.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;

/**
 * One row of the merchant revenue report: JPQL {@code join}, {@code GROUP BY}, {@code HAVING} and a
 * {@code select new} DTO projection.
 *
 * @param merchantId     merchant id
 * @param merchantCode   merchant code
 * @param merchantName   merchant name
 * @param currency       currency
 * @param paymentCount   number of captured/settled payments
 * @param capturedTotal  sum of captured amounts
 * @param refundedTotal  sum of refunded amounts
 * @param netRevenue     captured minus refunded
 */
@Schema(description = "Revenue per merchant and currency")
public record MerchantRevenueReport(
        @Schema(example = "1") Long merchantId,
        @Schema(example = "MER-BOOKS01") String merchantCode,
        @Schema(example = "Paper Trail Books") String merchantName,
        @Schema(example = "INR") String currency,
        @Schema(example = "2") Long paymentCount,
        @Schema(example = "4000.00") BigDecimal capturedTotal,
        @Schema(example = "500.00") BigDecimal refundedTotal,
        @Schema(example = "3500.00") BigDecimal netRevenue) {
}
