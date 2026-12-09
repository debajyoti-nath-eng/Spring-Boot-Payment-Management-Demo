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
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Body of {@code POST /api/v1/customers} and {@code PUT /api/v1/customers/{id}}.
 *
 * <p><b>Bean Validation</b> annotations on record components are checked when the controller parameter is
 * annotated {@code @Valid}; failures become a 400 problem detail listing each invalid field.</p>
 *
 * @param fullName    full name
 * @param email       unique e-mail address
 * @param phone       optional phone number in E.164 format
 * @param countryCode ISO-3166 alpha-2 country code
 */
@Schema(description = "Customer to create or replace")
public record CustomerRequest(
        @Schema(example = "Aarav Sharma") @NotBlank @Size(max = 120) String fullName,
        @Schema(example = "aarav.new@example.com") @NotBlank @Email @Size(max = 254) String email,
        @Schema(example = "+919800000009", description = "E.164 phone number")
        @Pattern(regexp = "^\\+[1-9]\\d{6,14}$", message = "must be in E.164 format, e.g. +919800000009") String phone,
        @Schema(example = "IN") @NotBlank @Pattern(regexp = "^[A-Z]{2}$", message = "must be an ISO-3166 alpha-2 code")
        String countryCode) {
}
