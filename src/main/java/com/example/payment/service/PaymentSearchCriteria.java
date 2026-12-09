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
package com.example.payment.service;

import com.example.payment.entity.PaymentStatus;
import java.math.BigDecimal;
import java.time.Instant;

/**
 * Filters of {@code GET /api/v1/payments}. Every field is optional ({@code null} = no filter).
 *
 * @param status     status
 * @param customerId customer id
 * @param merchantId merchant id
 * @param currency   currency
 * @param minAmount  minimum amount
 * @param maxAmount  maximum amount
 * @param from       created at or after
 * @param to         created before
 */
public record PaymentSearchCriteria(PaymentStatus status, Long customerId, Long merchantId, String currency,
                                    BigDecimal minAmount, BigDecimal maxAmount, Instant from, Instant to) {
}
