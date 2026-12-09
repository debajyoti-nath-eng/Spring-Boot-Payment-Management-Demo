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
 * <b>Custom class-level (cross-field) constraint</b> for {@code PaymentMethodRequest}.
 *
 * <p>Single-field annotations cannot express rules that depend on another field. This one is placed on the
 * whole record and checked by {@link CardDetailsValidator}:</p>
 * <ul>
 *   <li>a {@code CARD} needs {@code brand}, {@code expiryMonth} and {@code expiryYear}, and must not be
 *       expired;</li>
 *   <li>a {@code BANK_ACCOUNT} or {@code WALLET} must not have a brand or expiry.</li>
 * </ul>
 * <p>Each violation is reported against the offending field, so clients see e.g.
 * {@code expiryYear: card has expired}.</p>
 */
@Documented
@Constraint(validatedBy = CardDetailsValidator.class)
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
public @interface ValidCardDetails {

    /**
     * Default error message.
     *
     * @return the message
     */
    String message() default "inconsistent payment method details";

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
