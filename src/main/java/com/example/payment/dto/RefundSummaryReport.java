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
 * One row of the refunds-by-merchant report (a JPQL join over two associations,
 * {@code Refund -> Payment -> Merchant}).
 *
 * @param merchantId   merchant id
 * @param merchantName merchant name
 * @param currency     currency
 * @param refundCount  number of completed refunds
 * @param refundTotal  sum of completed refunds
 */
@Schema(description = "Completed refunds per merchant and currency")
public record RefundSummaryReport(
        @Schema(example = "1") Long merchantId,
        @Schema(example = "Paper Trail Books") String merchantName,
        @Schema(example = "INR") String currency,
        @Schema(example = "1") Long refundCount,
        @Schema(example = "500.00") BigDecimal refundTotal) {
}
