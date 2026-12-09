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

import com.example.payment.entity.LedgerTransaction;
import com.example.payment.entity.TransactionType;
import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.Instant;

/**
 * A ledger entry as returned by the API.
 *
 * @param id          database id
 * @param paymentId   payment
 * @param refundId    refund (REFUND entries only)
 * @param type        transaction type
 * @param amount      amount
 * @param currency    currency
 * @param description description
 * @param createdAt   creation time
 * @param createdBy   creating operator
 */
@Schema(description = "Ledger transaction (immutable)")
public record LedgerTransactionResponse(
        @Schema(example = "2") Long id,
        @Schema(example = "1") Long paymentId,
        Long refundId,
        @Schema(example = "CAPTURE") TransactionType type,
        @Schema(example = "1500.00") BigDecimal amount,
        @Schema(example = "INR") String currency,
        @Schema(example = "Capture") String description,
        Instant createdAt,
        @Schema(example = "system") String createdBy) {

    /**
     * Maps an entity (reads only the ids of the associations, which needs no extra query).
     *
     * @param t the entity
     * @return the DTO
     */
    public static LedgerTransactionResponse from(LedgerTransaction t) {
        return new LedgerTransactionResponse(t.getId(), t.getPayment().getId(),
                t.getRefund() != null ? t.getRefund().getId() : null, t.getType(), t.getAmount(), t.getCurrency(),
                t.getDescription(), t.getCreatedAt(), t.getCreatedBy());
    }
}
