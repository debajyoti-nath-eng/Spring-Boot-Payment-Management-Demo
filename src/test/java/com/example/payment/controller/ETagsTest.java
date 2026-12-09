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
package com.example.payment.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.payment.exception.PreconditionFailedException;
import org.junit.jupiter.api.Test;

/**
 * Tests for the ETag helpers.
 */
class ETagsTest {

    @Test
    void formatsAndParses() {
        assertThat(ETags.of(3L)).isEqualTo("\"3\"");
        assertThat(ETags.parseIfMatch("\"3\"")).isEqualTo(3L);
        assertThat(ETags.parseIfMatch("W/\"4\"")).isEqualTo(4L);
        assertThat(ETags.parseIfMatch(null)).isNull();
        assertThat(ETags.parseIfMatch("*")).isNull();
        assertThatThrownBy(() -> ETags.parseIfMatch("\"abc\"")).isInstanceOf(PreconditionFailedException.class);
    }

    @Test
    void matchesIfNoneMatchLists() {
        assertThat(ETags.matches(null, 1L)).isFalse();
        assertThat(ETags.matches("\"0\", W/\"1\"", 1L)).isTrue();
        assertThat(ETags.matches("*", 7L)).isTrue();
        assertThat(ETags.matches("\"2\"", 1L)).isFalse();
    }
}
