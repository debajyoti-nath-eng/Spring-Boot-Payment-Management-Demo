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

import com.example.payment.entity.Payment;
import com.example.payment.entity.PaymentStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.Instant;

/**
 * A payment as returned by the API.
 *
 * @param id                database id
 * @param paymentRef        public reference
 * @param customerId        paying customer id
 * @param customerName      paying customer name
 * @param merchantId        merchant id
 * @param merchantName      merchant name
 * @param paymentMethodId   payment method id
 * @param paymentMethod     masked payment method, e.g. {@code VISA **** 4242}
 * @param amount            authorized amount
 * @param currency          ISO-4217 code
 * @param capturedAmount    captured amount
 * @param refundedAmount    refunded amount
 * @param refundableAmount  captured minus refunded
 * @param status            status
 * @param description       description
 * @param failureReason     failure or cancellation reason
 * @param authorizationCode network authorization code
 * @param authorizedAt      authorization time
 * @param capturedAt        capture time
 * @param settledAt         settlement time
 * @param version           optimistic-locking version (ETag)
 * @param createdAt         creation time
 * @param updatedAt         last update time
 */
@Schema(description = "Payment")
public record PaymentResponse(
        @Schema(example = "2") Long id,
        @Schema(example = "PAY-SEED-0002") String paymentRef,
        @Schema(example = "1") Long customerId,
        @Schema(example = "Aarav Sharma") String customerName,
        @Schema(example = "1") Long merchantId,
        @Schema(example = "Paper Trail Books") String merchantName,
        @Schema(example = "1") Long paymentMethodId,
        @Schema(example = "VISA **** 4242") String paymentMethod,
        @Schema(example = "2500.00") BigDecimal amount,
        @Schema(example = "INR") String currency,
        @Schema(example = "2500.00") BigDecimal capturedAmount,
        @Schema(example = "0.00") BigDecimal refundedAmount,
        @Schema(example = "2500.00") BigDecimal refundableAmount,
        @Schema(example = "CAPTURED") PaymentStatus status,
        @Schema(example = "Textbook bundle") String description,
        String failureReason,
        @Schema(example = "A10002") String authorizationCode,
        Instant authorizedAt,
        Instant capturedAt,
        Instant settledAt,
        @Schema(example = "0") Long version,
        Instant createdAt,
        Instant updatedAt) {

    /**
     * Maps an entity. Call it inside a transaction, or after the associations were fetched with a
     * {@code join fetch}, because it reads the customer, merchant and payment method.
     *
     * @param p the entity
     * @return the DTO
     */
    public static PaymentResponse from(Payment p) {
        return new PaymentResponse(p.getId(), p.getPaymentRef(), p.getCustomer().getId(),
                p.getCustomer().getFullName(), p.getMerchant().getId(), p.getMerchant().getName(),
                p.getPaymentMethod().getId(), p.getPaymentMethod().getMaskedNumber(), p.getAmount(),
                p.getCurrency(), p.getCapturedAmount(), p.getRefundedAmount(), p.getRefundableAmount(),
                p.getStatus(), p.getDescription(), p.getFailureReason(), p.getAuthorizationCode(),
                p.getAuthorizedAt(), p.getCapturedAt(), p.getSettledAt(), p.getVersion(), p.getCreatedAt(),
                p.getUpdatedAt());
    }
}
