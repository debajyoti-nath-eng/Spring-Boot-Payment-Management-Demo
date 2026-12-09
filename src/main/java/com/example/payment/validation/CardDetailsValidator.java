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

import com.example.payment.dto.PaymentMethodRequest;
import com.example.payment.entity.PaymentMethodType;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import java.time.Clock;
import java.time.YearMonth;

/**
 * Checks {@link ValidCardDetails} on a {@link PaymentMethodRequest}.
 *
 * <p>Hibernate Validator creates validators itself; inside Spring Boot it uses Spring's
 * {@code SpringConstraintValidatorFactory}, so constructor injection would also work. A {@link Clock} is
 * used instead of {@code YearMonth.now()} directly so tests can fix "today".</p>
 */
public class CardDetailsValidator implements ConstraintValidator<ValidCardDetails, PaymentMethodRequest> {

    private final Clock clock;

    /** Creates a validator that uses the system clock (UTC). */
    public CardDetailsValidator() {
        this(Clock.systemUTC());
    }

    /**
     * Creates a validator with a fixed clock (tests).
     *
     * @param clock clock that defines the current month
     */
    public CardDetailsValidator(Clock clock) {
        this.clock = clock;
    }

    /**
     * Validates the cross-field rules.
     *
     * @param request the request, may be {@code null}
     * @param context used to report violations against single fields
     * @return {@code true} if consistent
     */
    @Override
    public boolean isValid(PaymentMethodRequest request, ConstraintValidatorContext context) {
        if (request == null || request.type() == null) {
            return true;   // @NotNull on type reports the missing value
        }
        context.disableDefaultConstraintViolation();
        boolean valid = true;
        if (request.type() == PaymentMethodType.CARD) {
            valid &= require(request.brand() != null, "brand", "is required for a CARD", context);
            valid &= require(request.expiryMonth() != null, "expiryMonth", "is required for a CARD", context);
            valid &= require(request.expiryYear() != null, "expiryYear", "is required for a CARD", context);
            if (request.expiryMonth() != null && request.expiryYear() != null
                    && request.expiryMonth() >= 1 && request.expiryMonth() <= 12) {
                YearMonth expiry = YearMonth.of(request.expiryYear(), request.expiryMonth());
                valid &= require(!expiry.isBefore(YearMonth.now(clock)), "expiryYear", "card has expired", context);
            }
        } else {
            valid &= require(request.brand() == null, "brand", "must be empty unless type is CARD", context);
            valid &= require(request.expiryMonth() == null && request.expiryYear() == null, "expiryMonth",
                    "must be empty unless type is CARD", context);
        }
        return valid;
    }

    private static boolean require(boolean condition, String field, String message,
                                   ConstraintValidatorContext context) {
        if (!condition) {
            context.buildConstraintViolationWithTemplate(message).addPropertyNode(field).addConstraintViolation();
        }
        return condition;
    }
}
