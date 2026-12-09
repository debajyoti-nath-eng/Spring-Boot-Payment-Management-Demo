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
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Body of {@code PATCH /api/v1/customers/{id}} (JSON merge patch, RFC 7396 style).
 *
 * <p>PUT replaces the whole resource; PATCH changes only the fields that are present. Here a {@code null}
 * (or missing) field means "leave unchanged", so every field is optional, but a value that is present must
 * still be valid.</p>
 *
 * @param fullName    new full name, or {@code null}
 * @param email       new e-mail address, or {@code null}
 * @param phone       new phone number, or {@code null}
 * @param countryCode new country code, or {@code null}
 */
@Schema(description = "Partial customer update; omitted fields are unchanged")
public record CustomerPatchRequest(
        @Schema(example = "Aarav K. Sharma") @Size(min = 1, max = 120) String fullName,
        @Schema(example = "aarav.k@example.com") @Email @Size(min = 3, max = 254) String email,
        @Schema(example = "+919800000010") @Pattern(regexp = "^\\+[1-9]\\d{6,14}$") String phone,
        @Schema(example = "IN") @Pattern(regexp = "^[A-Z]{2}$") String countryCode) {
}
