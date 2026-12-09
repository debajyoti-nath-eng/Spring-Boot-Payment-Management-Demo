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

import com.example.payment.entity.Customer;
import com.example.payment.entity.CustomerStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.List;

/**
 * A customer as returned by the API. Entities are never serialised directly: a DTO keeps the JSON contract
 * stable when the database model changes and avoids lazy-loading surprises.
 *
 * @param id             database id
 * @param fullName       full name
 * @param email          e-mail address
 * @param phone          phone number
 * @param countryCode    country code
 * @param status         life-cycle status
 * @param version        optimistic-locking version (also sent as the ETag)
 * @param createdAt      creation time
 * @param updatedAt      last update time
 * @param createdBy      creating operator
 * @param lastModifiedBy last modifying operator
 * @param paymentMethods payment methods; only on {@code GET /customers/{id}?expand=paymentMethods}
 */
@Schema(description = "Customer")
public record CustomerResponse(
        @Schema(example = "1") Long id,
        @Schema(example = "Aarav Sharma") String fullName,
        @Schema(example = "aarav.sharma@example.com") String email,
        @Schema(example = "+919800000001") String phone,
        @Schema(example = "IN") String countryCode,
        @Schema(example = "ACTIVE") CustomerStatus status,
        @Schema(example = "0") Long version,
        Instant createdAt,
        Instant updatedAt,
        @Schema(example = "system") String createdBy,
        @Schema(example = "system") String lastModifiedBy,
        List<PaymentMethodResponse> paymentMethods) {

    /**
     * Maps an entity without its payment methods.
     *
     * @param c the entity
     * @return the DTO
     */
    public static CustomerResponse from(Customer c) {
        return from(c, null);
    }

    /**
     * Maps an entity with an optional list of payment methods.
     *
     * @param c       the entity
     * @param methods payment methods to include, or {@code null} to omit the field
     * @return the DTO
     */
    public static CustomerResponse from(Customer c, List<PaymentMethodResponse> methods) {
        return new CustomerResponse(c.getId(), c.getFullName(), c.getEmail(), c.getPhone(), c.getCountryCode(),
                c.getStatus(), c.getVersion(), c.getCreatedAt(), c.getUpdatedAt(), c.getCreatedBy(),
                c.getLastModifiedBy(), methods);
    }
}
