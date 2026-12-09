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

import java.util.Optional;
import java.util.regex.Pattern;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.domain.AuditorAware;
import org.springframework.data.jpa.repository.config.EnableJpaAuditing;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/**
 * Spring Data JPA configuration.
 *
 * <p><b>Spring Data feature: JPA auditing.</b> {@code @EnableJpaAuditing} makes Spring fill the
 * {@code @CreatedDate}, {@code @LastModifiedDate}, {@code @CreatedBy} and {@code @LastModifiedBy} fields of
 * {@link com.example.payment.entity.AuditableEntity} automatically on every insert and update.</p>
 *
 * <p>The "who" comes from the {@link AuditorAware} bean below. A real system would take it from the
 * authenticated user (Spring Security); this demo has no login, so it reads the optional
 * {@code X-Operator-Id} request header and falls back to {@code "system"}.</p>
 */
@Configuration(proxyBeanMethods = false)
@EnableJpaAuditing(auditorAwareRef = "auditorAware")
public class JpaConfig {

    /** Creates the configuration; instantiated by Spring. */
    public JpaConfig() {
        // no state to initialise
    }

    /** Request header naming the operator who makes a change (optional). */
    public static final String OPERATOR_HEADER = "X-Operator-Id";
    /** Auditor used when no (valid) operator header is present, e.g. in batch jobs and tests. */
    public static final String DEFAULT_AUDITOR = "system";

    private static final Pattern SAFE_OPERATOR = Pattern.compile("^[A-Za-z0-9._@-]{1,64}$");

    /**
     * Supplies the current auditor for {@code created_by} / {@code last_modified_by}.
     *
     * @return an {@link AuditorAware} that never returns an empty value
     */
    @Bean
    public AuditorAware<String> auditorAware() {
        return () -> Optional.of(currentOperator());
    }

    /**
     * Reads {@code X-Operator-Id} from the current HTTP request, if there is one.
     * Only short values made of safe characters are accepted, so the column cannot be used to store
     * arbitrary text.
     *
     * @return the operator id, or {@value #DEFAULT_AUDITOR}
     */
    static String currentOperator() {
        if (RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attributes) {
            String operator = attributes.getRequest().getHeader(OPERATOR_HEADER);
            if (operator != null && SAFE_OPERATOR.matcher(operator).matches()) {
                return operator;
            }
        }
        return DEFAULT_AUDITOR;
    }
}
