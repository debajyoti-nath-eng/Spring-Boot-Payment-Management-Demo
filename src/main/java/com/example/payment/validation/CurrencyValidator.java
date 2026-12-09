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

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import java.util.Currency;
import java.util.regex.Pattern;

/**
 * Checks {@link ValidCurrency}: three upper-case letters that {@link Currency#getInstance(String)} accepts.
 */
public class CurrencyValidator implements ConstraintValidator<ValidCurrency, String> {

    /** Creates the validator; instantiated by Bean Validation. */
    public CurrencyValidator() {
        // no state to initialise
    }

    private static final Pattern THREE_UPPER = Pattern.compile("^[A-Z]{3}$");

    /**
     * Validates one value.
     *
     * @param value   the currency code, may be {@code null}
     * @param context validation context (unused)
     * @return {@code true} if {@code null} or a known ISO-4217 code
     */
    @Override
    public boolean isValid(String value, ConstraintValidatorContext context) {
        if (value == null) {
            return true;
        }
        if (!THREE_UPPER.matcher(value).matches()) {
            return false;
        }
        try {
            Currency.getInstance(value);
            return true;
        } catch (IllegalArgumentException e) {
            return false;
        }
    }
}
