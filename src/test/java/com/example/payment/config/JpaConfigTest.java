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
package com.example.payment.config;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/**
 * Tests for the auditor lookup.
 */
class JpaConfigTest {

    @AfterEach
    void reset() {
        RequestContextHolder.resetRequestAttributes();
    }

    @Test
    void defaultsToSystemOutsideRequests() {
        assertThat(new JpaConfig().auditorAware().getCurrentAuditor()).contains(JpaConfig.DEFAULT_AUDITOR);
    }

    @Test
    void usesSafeOperatorHeaderAndRejectsUnsafeOnes() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader(JpaConfig.OPERATOR_HEADER, "alice@example.com");
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
        assertThat(JpaConfig.currentOperator()).isEqualTo("alice@example.com");

        MockHttpServletRequest evil = new MockHttpServletRequest();
        evil.addHeader(JpaConfig.OPERATOR_HEADER, "bob\r\nadmin");
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(evil));
        assertThat(JpaConfig.currentOperator()).isEqualTo(JpaConfig.DEFAULT_AUDITOR);
    }
}
