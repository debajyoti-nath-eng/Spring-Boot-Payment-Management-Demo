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
 * One row of the "top spenders" report: {@code GROUP BY ... HAVING sum(...) >= :minTotal}.
 *
 * @param customerId    customer id
 * @param fullName      customer name
 * @param currency      currency
 * @param paymentCount  number of captured/settled payments
 * @param totalCaptured total captured amount
 */
@Schema(description = "Captured spend per customer and currency")
public record CustomerSpendReport(
        @Schema(example = "1") Long customerId,
        @Schema(example = "Aarav Sharma") String fullName,
        @Schema(example = "INR") String currency,
        @Schema(example = "2") Long paymentCount,
        @Schema(example = "4000.00") BigDecimal totalCaptured) {
}
