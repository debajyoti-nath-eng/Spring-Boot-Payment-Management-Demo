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
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Body of {@code PATCH /api/v1/payments/{id}}: the only field a client may edit directly. Everything else
 * changes through the state-transition actions (authorize, capture, cancel, refund).
 *
 * @param description new description
 */
@Schema(description = "Editable payment fields")
public record PaymentPatchRequest(
        @Schema(example = "Two paperbacks (gift wrapped)") @NotNull @Size(max = 255) String description) {
}
