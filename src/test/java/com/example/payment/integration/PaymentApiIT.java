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
package com.example.payment.integration;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.payment.controller.ApiHeaders;
import com.fasterxml.jackson.databind.JsonNode;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

/**
 * <b>Integration test</b> ({@code *IT}, run by Maven Failsafe in the {@code integration-test} phase): the
 * whole application on a random port with the real H2 database, Flyway, filters and Jackson, called over
 * HTTP with {@link TestRestTemplate}.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class PaymentApiIT {

    @Autowired private TestRestTemplate rest;

    private HttpHeaders json(String idempotencyKey) {
        HttpHeaders h = new HttpHeaders();
        h.setContentType(MediaType.APPLICATION_JSON);
        h.set(ApiHeaders.CORRELATION_ID, "it-test-1");
        h.set("X-Operator-Id", "it-tester");
        if (idempotencyKey != null) {
            h.set(ApiHeaders.IDEMPOTENCY_KEY, idempotencyKey);
        }
        return h;
    }

    private ResponseEntity<JsonNode> post(String url, String body, String key) {
        return rest.exchange(url, HttpMethod.POST, new HttpEntity<>(body, json(key)), JsonNode.class);
    }

    @Test
    void fullPaymentLifecycleOverHttp() {
        String body = "{\"customerId\":2,\"merchantId\":2,\"paymentMethodId\":3,\"amount\":40.00,\"currency\":\"GBP\"}";
        ResponseEntity<JsonNode> created = post("/api/v1/payments", body, "it-lifecycle-0001");
        assertThat(created.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(created.getHeaders().getFirst(ApiHeaders.CORRELATION_ID)).isEqualTo("it-test-1");
        long id = created.getBody().get("id").asLong();

        ResponseEntity<JsonNode> replay = post("/api/v1/payments", body, "it-lifecycle-0001");
        assertThat(replay.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(replay.getBody().get("id").asLong()).isEqualTo(id);

        assertThat(post("/api/v1/payments/" + id + "/authorize", null, null).getBody().get("status").asText())
                .isEqualTo("AUTHORIZED");
        ResponseEntity<JsonNode> captured = post("/api/v1/payments/" + id + "/capture", "{\"amount\":30.00}", null);
        assertThat(captured.getBody().get("capturedAmount").decimalValue()).isEqualByComparingTo("30.00");

        ResponseEntity<JsonNode> refund = post("/api/v1/payments/" + id + "/refunds",
                "{\"amount\":10.00,\"reason\":\"one item returned\"}", "it-refund-00001");
        assertThat(refund.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        ResponseEntity<JsonNode> tooMuch = post("/api/v1/payments/" + id + "/refunds",
                "{\"amount\":25.00,\"reason\":\"too much\"}", "it-refund-00002");
        assertThat(tooMuch.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);

        assertThat(post("/api/v1/payments/" + id + "/settle", null, null).getBody().get("status").asText())
                .isEqualTo("SETTLED");

        JsonNode ledger = rest.getForObject("/api/v1/payments/" + id + "/transactions", JsonNode.class);
        assertThat(ledger).extracting(n -> n.get("type").asText())
                .containsExactly("AUTHORIZATION", "CAPTURE", "REFUND", "SETTLEMENT");
        JsonNode refunds = rest.getForObject("/api/v1/payments/" + id + "/refunds", JsonNode.class);
        assertThat(refunds).hasSize(1);
        assertThat(rest.getForEntity("/api/v1/payments/" + id + "/refunds/" + refunds.get(0).get("id").asLong(),
                JsonNode.class).getStatusCode()).isEqualTo(HttpStatus.OK);

        // optimistic locking over HTTP: PATCH with the current ETag works, with a stale one fails
        ResponseEntity<JsonNode> current = rest.getForEntity("/api/v1/payments/" + id, JsonNode.class);
        String etag = current.getHeaders().getETag();
        HttpHeaders h = json(null);
        h.setIfMatch(etag);
        ResponseEntity<JsonNode> patched = rest.exchange("/api/v1/payments/" + id, HttpMethod.PATCH,
                new HttpEntity<>("{\"description\":\"patched\"}", h), JsonNode.class);
        assertThat(patched.getStatusCode()).isEqualTo(HttpStatus.OK);
        ResponseEntity<JsonNode> stale = rest.exchange("/api/v1/payments/" + id, HttpMethod.PATCH,
                new HttpEntity<>("{\"description\":\"again\"}", h), JsonNode.class);
        assertThat(stale.getStatusCode()).isEqualTo(HttpStatus.PRECONDITION_FAILED);
    }

    @Test
    void declineIsPersistedEvenThoughTheRequestFails() {
        String body = "{\"customerId\":1,\"merchantId\":1,\"paymentMethodId\":1,\"amount\":75000,\"currency\":\"INR\"}";
        long id = post("/api/v1/payments", body, "it-decline-00001").getBody().get("id").asLong();
        ResponseEntity<JsonNode> declined = post("/api/v1/payments/" + id + "/authorize", null, null);
        assertThat(declined.getStatusCode()).isEqualTo(HttpStatus.PAYMENT_REQUIRED);
        assertThat(declined.getHeaders().getContentType()).hasToString("application/problem+json");
        // REQUIRES_NEW committed the FAILED status although the authorize transaction rolled back
        JsonNode p = rest.getForObject("/api/v1/payments/" + id, JsonNode.class);
        assertThat(p.get("status").asText()).isEqualTo("FAILED");
        assertThat(p.get("failureReason").asText()).contains("limit");
    }

    @Test
    void customerAndPaymentMethodFlow() {
        ResponseEntity<JsonNode> c = post("/api/v1/customers",
                "{\"fullName\":\"It Tester\",\"email\":\"it.tester@example.com\",\"countryCode\":\"IN\"}", null);
        assertThat(c.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(c.getBody().get("createdBy").asText()).isEqualTo("it-tester");   // JPA auditing + X-Operator-Id
        long id = c.getBody().get("id").asLong();
        ResponseEntity<JsonNode> pm = post("/api/v1/customers/" + id + "/payment-methods",
                "{\"type\":\"CARD\",\"token\":\"tok_itTestCard000001\",\"brand\":\"RUPAY\",\"last4\":\"6070\","
                        + "\"expiryMonth\":10,\"expiryYear\":2031}", null);
        assertThat(pm.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(pm.getBody().get("maskedNumber").asText()).isEqualTo("RUPAY **** 6070");
        assertThat(pm.getBody().has("token")).isFalse();   // the token is never returned

        JsonNode customer = rest.getForObject("/api/v1/customers/" + id + "?expand=paymentMethods", JsonNode.class);
        assertThat(customer.get("version").asLong()).isEqualTo(1L);   // OPTIMISTIC_FORCE_INCREMENT
        assertThat(customer.get("paymentMethods")).hasSize(1);

        HttpHeaders put = json(null);
        put.setIfMatch("\"1\"");
        ResponseEntity<JsonNode> replaced = rest.exchange("/api/v1/customers/" + id, HttpMethod.PUT, new HttpEntity<>(
                "{\"fullName\":\"It Tester\",\"email\":\"it.tester2@example.com\",\"countryCode\":\"GB\"}", put),
                JsonNode.class);
        assertThat(replaced.getStatusCode()).isEqualTo(HttpStatus.OK);
        ResponseEntity<JsonNode> patchedCustomer = rest.exchange("/api/v1/customers/" + id, HttpMethod.PATCH,
                new HttpEntity<>("{\"phone\":\"+447700900123\"}", json(null)), JsonNode.class);
        assertThat(patchedCustomer.getBody().get("phone").asText()).isEqualTo("+447700900123");
        ResponseEntity<JsonNode> bulk = rest.exchange("/api/v1/customers/status", HttpMethod.PATCH,
                new HttpEntity<>("{\"ids\":[" + id + "],\"status\":\"CLOSED\"}", json(null)), JsonNode.class);
        assertThat(bulk.getBody().get("affected").asInt()).isEqualTo(1);
        assertThat(rest.getForObject("/api/v1/customers?status=CLOSED", JsonNode.class).get("totalElements").asInt())
                .isEqualTo(1);

        long pmId = pm.getBody().get("id").asLong();
        assertThat(rest.exchange("/api/v1/customers/" + id + "/payment-methods/" + pmId + "/default", HttpMethod.PUT,
                null, JsonNode.class).getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(rest.exchange("/api/v1/customers/" + id + "/payment-methods?expired=true", HttpMethod.DELETE,
                null, JsonNode.class).getBody().get("affected").asInt()).isZero();
        assertThat(rest.exchange("/api/v1/customers/" + id + "/payment-methods/" + pmId, HttpMethod.DELETE,
                null, Void.class).getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);

        ResponseEntity<Void> deleted = rest.exchange("/api/v1/customers/" + id, HttpMethod.DELETE, null, Void.class);
        assertThat(deleted.getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);
    }

    @Test
    void malformedSortIsA400NotA500() {
        // Found by the OWASP ZAP scan: a stray '%' in sort used to escape as a 500.
        ResponseEntity<JsonNode> r = rest.exchange(URI.create(rest.getRootUri() + "/api/v1/payments?sort=%25SYSTEMROOT%25"),
                HttpMethod.GET, null, JsonNode.class);
        assertThat(r.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(r.getBody().get("type").asText()).isEqualTo("urn:problem-type:invalid-request");
    }

    @Test
    void reportsRespond() {
        for (String url : new String[] {"/api/v1/reports/payment-status", "/api/v1/reports/top-spenders",
            "/api/v1/reports/refunds-by-merchant", "/api/v1/reports/merchant-balances",
            "/api/v1/reports/payments-above-merchant-average", "/api/v1/merchants/1/daily-volume",
            "/api/v1/reports/merchant-revenue?from=2026-01-01T00:00:00Z&to=2027-01-01T00:00:00Z",
            "/api/v1/transactions?type=CAPTURE", "/api/v1/transactions/latest?limit=3", "/api/v1/transactions/1",
            "/api/v1/merchants?status=ACTIVE", "/api/v1/merchants/active?country=IN", "/api/v1/customers/without-payments"}) {
            assertThat(rest.getForEntity(url, String.class).getStatusCode()).as(url).isEqualTo(HttpStatus.OK);
        }
    }

    @Test
    void swaggerUiAndOpenApiAreServedAndTheCommittedSpecIsCurrent() throws Exception {
        ResponseEntity<String> ui = rest.getForEntity("/swagger-ui/index.html", String.class);
        assertThat(ui.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(ui.getBody()).contains("Swagger UI");

        String live = rest.getForObject("/v3/api-docs.yaml", String.class);
        assertThat(live).contains("title: Payment Management System API").contains("name: Apache-2.0");

        // docs/openapi.yaml is the exported copy used by ZAP and readers; it must list the same paths.
        Path committed = Path.of("docs", "openapi.yaml");
        if (Files.exists(committed)) {
            assertThat(paths(Files.readString(committed))).isEqualTo(paths(live));
        }
    }

    private static Set<String> paths(String yaml) {
        Set<String> result = new HashSet<>();
        Matcher m = Pattern.compile("(?m)^  (/[^:]*):\\s*$").matcher(yaml);
        while (m.find()) {
            result.add(m.group(1));
        }
        return result;
    }
}
