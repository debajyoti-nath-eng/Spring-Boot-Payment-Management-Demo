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

import com.example.payment.entity.CustomerStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.util.List;

/**
 * Body of {@code PATCH /api/v1/customers/status}: change the status of many customers with one JPQL
 * bulk {@code UPDATE}.
 *
 * <p>{@code List<@NotNull @Positive Long>} shows <b>container element constraints</b>: every element of the
 * list is validated, not just the list itself.</p>
 *
 * @param ids    customer ids (1 to 100)
 * @param status new status
 */
@Schema(description = "Bulk status change")
public record BulkStatusRequest(
        @Schema(example = "[3]") @NotEmpty @Size(max = 100) List<@NotNull @Positive Long> ids,
        @Schema(example = "ACTIVE") @NotNull CustomerStatus status) {
}
