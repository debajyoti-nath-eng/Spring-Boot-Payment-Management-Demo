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

import com.example.payment.entity.Merchant;
import com.example.payment.entity.MerchantStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.Instant;

/**
 * A merchant as returned by the API.
 *
 * @param id                 database id
 * @param merchantCode       business key
 * @param name               display name
 * @param categoryCode       merchant category code
 * @param countryCode        country code
 * @param settlementCurrency settlement currency
 * @param feeRate            fee rate
 * @param status             status
 * @param version            optimistic-locking version (ETag)
 * @param createdAt          creation time
 * @param updatedAt          last update time
 */
@Schema(description = "Merchant")
public record MerchantResponse(
        @Schema(example = "1") Long id,
        @Schema(example = "MER-BOOKS01") String merchantCode,
        @Schema(example = "Paper Trail Books") String name,
        @Schema(example = "5942") String categoryCode,
        @Schema(example = "IN") String countryCode,
        @Schema(example = "INR") String settlementCurrency,
        @Schema(example = "0.0200") BigDecimal feeRate,
        @Schema(example = "ACTIVE") MerchantStatus status,
        @Schema(example = "0") Long version,
        Instant createdAt,
        Instant updatedAt) {

    /**
     * Maps an entity.
     *
     * @param m the entity
     * @return the DTO
     */
    public static MerchantResponse from(Merchant m) {
        return new MerchantResponse(m.getId(), m.getMerchantCode(), m.getName(), m.getCategoryCode(),
                m.getCountryCode(), m.getSettlementCurrency(), m.getFeeRate(), m.getStatus(), m.getVersion(),
                m.getCreatedAt(), m.getUpdatedAt());
    }
}
