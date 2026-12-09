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

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.math.BigDecimal;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * Type-safe binding of the {@code payment.*} keys in {@code application.yml}.
 *
 * <p><b>Spring Boot feature: {@code @ConfigurationProperties}</b> on a record. Spring Boot creates the record
 * from the properties at start-up; {@code @Validated} makes start-up fail if a value is missing or invalid,
 * instead of failing later at run time.</p>
 *
 * @param gateway    rules of the simulated card network
 * @param settlement settlement batch settings
 */
@Validated
@ConfigurationProperties(prefix = "payment")
public record PaymentProperties(@NotNull Gateway gateway, @NotNull Settlement settlement) {

    /**
     * Simulated gateway rules.
     *
     * @param maxAmount authorizations above this amount are declined
     */
    public record Gateway(@NotNull @DecimalMin("0.01") BigDecimal maxAmount) {
    }

    /**
     * Settlement batch settings.
     *
     * @param delayHours captured payments older than this many hours are settled by the batch
     */
    public record Settlement(@Positive int delayHours) {
    }
}
