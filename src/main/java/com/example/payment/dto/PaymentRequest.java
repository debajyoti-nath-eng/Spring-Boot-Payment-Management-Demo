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

import com.example.payment.validation.ValidCurrency;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

/**
 * Body of {@code POST /api/v1/payments}. Sent together with an {@code Idempotency-Key} header.
 *
 * @param customerId      paying customer
 * @param merchantId      receiving merchant
 * @param paymentMethodId one of the customer's payment methods
 * @param amount          positive amount, at most 2 decimals
 * @param currency        ISO-4217 code
 * @param description     optional free text
 */
@Schema(description = "Payment to create (status INITIATED)")
public record PaymentRequest(
        @Schema(example = "1") @NotNull @Positive Long customerId,
        @Schema(example = "1") @NotNull @Positive Long merchantId,
        @Schema(example = "1") @NotNull @Positive Long paymentMethodId,
        @Schema(example = "1249.50") @NotNull @DecimalMin("0.01") @Digits(integer = 15, fraction = 2) BigDecimal amount,
        @Schema(example = "INR") @NotBlank @ValidCurrency String currency,
        @Schema(example = "Two paperbacks") @Size(max = 255) String description) {
}
