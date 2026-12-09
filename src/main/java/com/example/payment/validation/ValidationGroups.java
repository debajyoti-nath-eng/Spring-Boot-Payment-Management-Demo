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
package com.example.payment.validation;

import jakarta.validation.groups.Default;

/**
 * <b>Bean Validation groups</b>: let one DTO carry different rules for different operations.
 *
 * <p>Example: {@code MerchantRequest.merchantCode} is required when a merchant is created
 * ({@link Create}) but must be absent on an update ({@link Update}), because the code is an immutable
 * business key. The controller chooses the group with {@code @Validated(Create.class)}.</p>
 *
 * <p>Both groups extend {@link Default}, so constraints declared without a {@code groups} attribute
 * (for example {@code @NotBlank name}) are checked in both cases.</p>
 */
public final class ValidationGroups {

    private ValidationGroups() {
    }

    /** Rules for creating a resource (POST). */
    public interface Create extends Default {
    }

    /** Rules for replacing a resource (PUT). */
    public interface Update extends Default {
    }
}
