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

/**
 * Result of a bulk JPQL {@code UPDATE}/{@code DELETE} (a {@code @Modifying} query returns the number of
 * affected rows).
 *
 * @param operation what was done
 * @param affected  number of rows changed or deleted
 */
@Schema(description = "Result of a bulk operation")
public record BulkOperationResult(
        @Schema(example = "customer-status-update") String operation,
        @Schema(example = "2") int affected) {
}
