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

import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Provides the {@link Clock} used for every timestamp the services compute.
 *
 * <p>Injecting a clock instead of calling {@code Instant.now()} lets tests replace it with
 * {@code Clock.fixed(...)} and assert exact times.</p>
 */
@Configuration(proxyBeanMethods = false)
public class ClockConfig {

    /** Creates the configuration; instantiated by Spring. */
    public ClockConfig() {
        // no state to initialise
    }

    /**
     * The application clock.
     *
     * @return a UTC system clock
     */
    @Bean
    public Clock clock() {
        return Clock.systemUTC();
    }
}
