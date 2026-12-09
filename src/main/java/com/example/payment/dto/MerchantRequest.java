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

import com.example.payment.entity.MerchantStatus;
import com.example.payment.validation.ValidCurrency;
import com.example.payment.validation.ValidationGroups.Create;
import com.example.payment.validation.ValidationGroups.Update;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Null;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

/**
 * Body of {@code POST /api/v1/merchants} (group {@link Create}) and {@code PUT /api/v1/merchants/{id}}
 * (group {@link Update}).
 *
 * <p><b>Validation groups in action:</b></p>
 * <ul>
 *   <li>{@code merchantCode} is required and pattern-checked on create, and must be {@code null} on update
 *       (the code is immutable);</li>
 *   <li>{@code status} must be {@code null} on create (new merchants start ACTIVE) and is required on update
 *       (PUT replaces the whole resource);</li>
 *   <li>all other constraints have no group, i.e. the {@code Default} group, which both groups extend.</li>
 * </ul>
 *
 * @param merchantCode       business key, e.g. {@code MER-SHOP001} (create only)
 * @param name               display name
 * @param categoryCode       4-digit merchant category code
 * @param countryCode        ISO-3166 alpha-2 country code
 * @param settlementCurrency ISO-4217 settlement currency (custom {@link ValidCurrency} constraint)
 * @param feeRate            fee as a fraction between 0 and 0.2
 * @param status             merchant status (update only)
 */
@Schema(description = "Merchant to create (merchantCode required, status omitted) or replace (status required, merchantCode omitted)")
public record MerchantRequest(
        @Schema(example = "MER-SHOP001")
        @NotBlank(groups = Create.class)
        @Pattern(regexp = "^MER-[A-Z0-9]{4,16}$", groups = Create.class, message = "must look like MER-SHOP001")
        @Null(groups = Update.class, message = "cannot be changed")
        String merchantCode,
        @Schema(example = "Corner Shop") @NotBlank @Size(max = 120) String name,
        @Schema(example = "5411") @NotBlank @Pattern(regexp = "^\\d{4}$", message = "must be a 4-digit MCC") String categoryCode,
        @Schema(example = "IN") @NotBlank @Pattern(regexp = "^[A-Z]{2}$", message = "must be an ISO-3166 alpha-2 code")
        String countryCode,
        @Schema(example = "INR") @NotBlank @ValidCurrency String settlementCurrency,
        @Schema(example = "0.0175") @NotNull @DecimalMin("0.0") @DecimalMax("0.2") @Digits(integer = 1, fraction = 4)
        BigDecimal feeRate,
        @Schema(example = "ACTIVE") @Null(groups = Create.class, message = "must not be set on create")
        @NotNull(groups = Update.class) MerchantStatus status) {
}
