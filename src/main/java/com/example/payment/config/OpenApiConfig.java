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

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Contact;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.info.License;
import io.swagger.v3.oas.models.servers.Server;
import io.swagger.v3.oas.models.tags.Tag;
import java.util.List;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * <b>springdoc-openapi</b>: generates an OpenAPI 3 document from the controllers at run time.
 *
 * <ul>
 *   <li>JSON document: {@code /v3/api-docs}; YAML: {@code /v3/api-docs.yaml}
 *       (a copy is committed as {@code docs/openapi.yaml})</li>
 *   <li>Interactive Swagger UI: {@code /swagger-ui.html}</li>
 * </ul>
 *
 * <p>This bean adds the document-level metadata: title, description, version, contact, license, servers
 * and tag descriptions. Endpoints, parameters and schemas are read from the Spring MVC annotations and
 * from springdoc's {@code @Tag}, {@code @Operation}, {@code @ApiResponse}, {@code @Parameter} and
 * {@code @Schema} annotations on the controllers and DTOs.</p>
 */
@Configuration(proxyBeanMethods = false)
public class OpenApiConfig {

    /** Creates the configuration; instantiated by Spring. */
    public OpenApiConfig() {
        // no state to initialise
    }

    /** Version of the public API (the {@code /api/v1} prefix). */
    public static final String API_VERSION = "v1";

    /**
     * Builds the document-level OpenAPI metadata shown at the top of Swagger UI.
     *
     * @return the OpenAPI model springdoc merges with what it discovers from the controllers
     */
    @Bean
    public OpenAPI paymentManagementOpenApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("Payment Management System API")
                        .version(API_VERSION)
                        .description("""
                                Proof-of-concept Payment Management API: customers, tokenised payment methods, \
                                merchants, payments with a status lifecycle (INITIATED -> AUTHORIZED -> CAPTURED \
                                -> SETTLED, or FAILED / CANCELLED), refunds, an append-only ledger and reports.

                                Shows every kind of Spring REST endpoint (GET, POST, PUT, PATCH, DELETE, HEAD, \
                                OPTIONS), Idempotency-Key, X-Correlation-Id, ETag / If-Match optimistic locking, \
                                paging, sorting, filtering and RFC 9457 problem details.

                                No real card data is ever accepted, stored or logged: payment methods are \
                                referenced by vault tokens (tok_...) and only the brand and last four digits are kept.""")
                        .contact(new Contact()
                                .name("Debajyoti Nath")
                                .url("https://github.com/debajyoti-nath-eng"))
                        .license(new License()
                                .name("Apache-2.0")
                                .url("https://www.apache.org/licenses/LICENSE-2.0")))
                .servers(List.of(new Server().url("http://localhost:8090").description("Local (default port 8090)")))
                .tags(List.of(
                        new Tag().name("Customers").description("Customer CRUD, search and bulk status changes"),
                        new Tag().name("Payment Methods").description("Tokenised cards, bank accounts and wallets of a customer"),
                        new Tag().name("Merchants").description("Merchant CRUD with validation groups and projections"),
                        new Tag().name("Payments").description("Payment lifecycle: create, authorize, capture, cancel, settle"),
                        new Tag().name("Refunds").description("Full and partial refunds of captured payments"),
                        new Tag().name("Ledger").description("Append-only ledger transactions (read only)"),
                        new Tag().name("Reports").description("Aggregates, subqueries, projections and native queries")));
    }
}
