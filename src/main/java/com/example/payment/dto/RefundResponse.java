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

import com.example.payment.entity.Refund;
import com.example.payment.entity.RefundStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.Instant;

/**
 * A refund as returned by the API.
 *
 * @param id        database id
 * @param refundRef public reference
 * @param paymentId refunded payment
 * @param amount    amount
 * @param currency  currency
 * @param reason    reason
 * @param status    status
 * @param createdAt creation time
 */
@Schema(description = "Refund")
public record RefundResponse(
        @Schema(example = "1") Long id,
        @Schema(example = "RFD-SEED-0001") String refundRef,
        @Schema(example = "1") Long paymentId,
        @Schema(example = "500.00") BigDecimal amount,
        @Schema(example = "INR") String currency,
        @Schema(example = "One book arrived damaged") String reason,
        @Schema(example = "COMPLETED") RefundStatus status,
        Instant createdAt) {

    /**
     * Maps an entity.
     *
     * @param r the entity
     * @return the DTO
     */
    public static RefundResponse from(Refund r) {
        return new RefundResponse(r.getId(), r.getRefundRef(), r.getPayment().getId(), r.getAmount(),
                r.getCurrency(), r.getReason(), r.getStatus(), r.getCreatedAt());
    }
}
