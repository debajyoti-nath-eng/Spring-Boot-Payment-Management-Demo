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
package com.example.payment;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

/**
 * Entry point of the <b>Payment Management System</b> proof of concept.
 *
 * <p><b>Spring Boot feature: {@code @SpringBootApplication}.</b> It combines three annotations:</p>
 * <ul>
 *   <li>{@code @Configuration}: this class may declare {@code @Bean}s;</li>
 *   <li>{@code @EnableAutoConfiguration}: Spring Boot configures Tomcat, Spring MVC, the DataSource,
 *       Hibernate, Flyway, Jackson and springdoc from the jars on the classpath and {@code application.yml};</li>
 *   <li>{@code @ComponentScan}: every {@code @Component}, {@code @Service}, {@code @Repository} and
 *       {@code @RestController} in this package and its sub-packages becomes a Spring bean.</li>
 * </ul>
 *
 * <p>{@code @ConfigurationPropertiesScan} registers the {@code @ConfigurationProperties} records (for
 * example {@link com.example.payment.config.PaymentProperties}) that bind the {@code payment.*} keys.</p>
 *
 * <p>Run it with {@code mvn spring-boot:run} or {@code java -jar target/spring-boot-payment-management-*.jar}
 * and open {@code http://localhost:8090/swagger-ui.html}.</p>
 */
@SpringBootApplication
@ConfigurationPropertiesScan
public class PaymentManagementApplication {

    /** Creates the application class; instantiated by Spring Boot. */
    public PaymentManagementApplication() {
        // no state to initialise
    }

    /**
     * Starts the Spring application context and the embedded Tomcat server.
     *
     * @param args command-line arguments, e.g. {@code --server.port=8091}
     */
    public static void main(String[] args) {
        SpringApplication.run(PaymentManagementApplication.class, args);
    }
}
