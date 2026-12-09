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

import jakarta.validation.Constraint;
import jakarta.validation.Payload;
import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * <b>Custom Bean Validation constraint</b>: the value must be an upper-case ISO-4217 currency code known to
 * the JDK ({@link java.util.Currency}), e.g. {@code INR}, {@code GBP}, {@code USD}.
 *
 * <p>A custom constraint is an annotation marked {@code @Constraint(validatedBy = ...)} plus a
 * {@link jakarta.validation.ConstraintValidator} implementation ({@link CurrencyValidator}). It is then used
 * like any built-in constraint. {@code null} is considered valid; combine with {@code @NotBlank} when the
 * value is required.</p>
 */
@Documented
@Constraint(validatedBy = CurrencyValidator.class)
@Target({ElementType.FIELD, ElementType.PARAMETER, ElementType.RECORD_COMPONENT, ElementType.TYPE_USE})
@Retention(RetentionPolicy.RUNTIME)
public @interface ValidCurrency {

    /**
     * Error message (may use message interpolation).
     *
     * @return the message
     */
    String message() default "must be an ISO-4217 currency code such as INR, GBP or USD";

    /**
     * Validation groups this constraint belongs to.
     *
     * @return the groups
     */
    Class<?>[] groups() default {};

    /**
     * Payload for clients of the Bean Validation API.
     *
     * @return the payload
     */
    Class<? extends Payload>[] payload() default {};
}
