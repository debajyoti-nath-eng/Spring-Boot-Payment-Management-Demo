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

import com.example.payment.entity.PaymentStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;

/**
 * One row of the payment status report, built by a JPQL <b>constructor expression</b>
 * ({@code select new com.example.payment.dto.PaymentStatusSummary(...)}) with {@code GROUP BY}.
 *
 * @param status       payment status
 * @param currency     currency
 * @param paymentCount number of payments
 * @param totalAmount  sum of their amounts
 */
@Schema(description = "Payments grouped by status and currency")
public record PaymentStatusSummary(
        @Schema(example = "CAPTURED") PaymentStatus status,
        @Schema(example = "INR") String currency,
        @Schema(example = "1") Long paymentCount,
        @Schema(example = "2500.00") BigDecimal totalAmount) {
}
