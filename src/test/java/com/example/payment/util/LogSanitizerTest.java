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
package com.example.payment.util;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/**
 * Tests for {@link LogSanitizer}: log forging and card-number masking.
 */
class LogSanitizerTest {

    @Test
    void nullBecomesLiteral() {
        assertThat(LogSanitizer.sanitize(null)).isEqualTo("null");
    }

    @Test
    void controlCharactersAreReplaced() {
        assertThat(LogSanitizer.sanitize("a\r\nFAKE LOG LINE\tb")).isEqualTo("a__FAKE LOG LINE_b");
    }

    @Test
    void cardNumbersAreMaskedInAnyCommonFormat() {
        assertThat(LogSanitizer.sanitize("pan=4111111111111111")).isEqualTo("pan=" + LogSanitizer.PAN_MASK);
        assertThat(LogSanitizer.sanitize("4111 1111 1111 1111 ok")).isEqualTo(LogSanitizer.PAN_MASK + " ok");
        assertThat(LogSanitizer.sanitize("4111-1111-1111-1111")).isEqualTo(LogSanitizer.PAN_MASK);
        assertThat(LogSanitizer.sanitize("order 123456")).isEqualTo("order 123456");   // short numbers stay
    }

    @Test
    void longValuesAreTruncated() {
        String result = LogSanitizer.sanitize("x".repeat(500));
        assertThat(result).hasSize(LogSanitizer.MAX_LENGTH + 3).endsWith("...");
    }
}
