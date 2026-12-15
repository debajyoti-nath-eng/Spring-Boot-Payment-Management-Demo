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

import static io.restassured.RestAssured.given;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.greaterThan;
import static org.hamcrest.Matchers.hasItems;

import com.example.payment.controller.ApiHeaders;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import io.restassured.response.Response;
import java.util.UUID;
import org.springframework.boot.test.web.server.LocalServerPort;

/** Cucumber glue that exercises the running API through RestAssured. */
public class PaymentApiSteps {

    @LocalServerPort
    private int port;

    private Response response;
    private long paymentId;
    private String idempotencyKey;
    private String paymentBody;

    @Given("the payment API is available")
    public void paymentApiIsAvailable() {
        response = given().port(port).when().get("/actuator/health");
        response.then().statusCode(200);
    }

    @When("I create a payment for {string} with idempotency key {string}")
    public void createPayment(String amount, String key) {
        idempotencyKey = key + "-" + UUID.randomUUID();
        paymentBody = paymentBody(amount);
        response = postPayment();
        if (response.statusCode() == 201) {
            paymentId = response.jsonPath().getLong("id");
        }
    }

    @When("I retry the payment request")
    public void retryPayment() {
        response = postPayment();
    }

    @When("I authorize the payment")
    public void authorizePayment() {
        response = given().port(port).when().post("/api/v1/payments/{id}/authorize", paymentId);
    }

    @When("I capture {string} from the payment")
    public void capturePayment(String amount) {
        response = given().port(port)
                .contentType("application/json")
                .body("{\"amount\":" + amount + "}")
                .when()
                .post("/api/v1/payments/{id}/capture", paymentId);
    }

    @When("I refund {string} from the payment")
    public void refundPayment(String amount) {
        response = given().port(port)
                .contentType("application/json")
                .header(ApiHeaders.IDEMPOTENCY_KEY, "cucumber-refund-" + UUID.randomUUID())
                .body("{\"amount\":" + amount + ",\"reason\":\"Cucumber integration test\"}")
                .when()
                .post("/api/v1/payments/{id}/refunds", paymentId);
    }

    @When("I settle the payment")
    public void settlePayment() {
        response = given().port(port).when().post("/api/v1/payments/{id}/settle", paymentId);
    }

    @When("I read the payment ledger")
    public void readPaymentLedger() {
        response = given().port(port).when().get("/api/v1/payments/{id}/transactions", paymentId);
    }

    @When("I submit a payment with an invalid amount")
    public void submitInvalidPayment() {
        response = given().port(port)
                .contentType("application/json")
                .header(ApiHeaders.IDEMPOTENCY_KEY, "cucumber-invalid-" + UUID.randomUUID())
                .body(paymentBody("0.00"))
                .when()
                .post("/api/v1/payments");
    }

    @When("I request the payment status report")
    public void requestPaymentStatusReport() {
        response = given().port(port).when().get("/api/v1/reports/payment-status");
    }

    @Then("the response status is {int}")
    public void responseStatusIs(int status) {
        response.then().statusCode(status);
    }

    @Then("the response contains a payment id")
    public void responseContainsPaymentId() {
        response.then().body("id", greaterThan(0));
    }

    @Then("the response indicates an idempotent replay")
    public void responseIndicatesReplay() {
        response.then().header(ApiHeaders.IDEMPOTENT_REPLAYED, "true");
    }

    @Then("the response contains the original payment id")
    public void responseContainsOriginalPaymentId() {
        assertThat(response.jsonPath().getLong("id")).isEqualTo(paymentId);
    }

    @Then("the payment status is {string}")
    public void paymentStatusIs(String status) {
        response.then().body("status", org.hamcrest.Matchers.equalTo(status));
    }

    @Then("the ledger contains the complete payment lifecycle")
    public void ledgerContainsLifecycle() {
        response.then().body("type", hasItems("AUTHORIZATION", "CAPTURE", "REFUND", "SETTLEMENT"));
    }

    @Then("the response is an RFC 9457 validation problem")
    public void responseIsValidationProblem() {
        response.then()
                .contentType("application/problem+json")
                .body("type", org.hamcrest.Matchers.equalTo("urn:problem-type:validation-error"));
    }

    @Then("the report includes settled payments")
    public void reportIncludesSettledPayments() {
        response.then().body("status", hasItems("SETTLED"));
    }

    private Response postPayment() {
        return given().port(port)
                .contentType("application/json")
                .header(ApiHeaders.IDEMPOTENCY_KEY, idempotencyKey)
                .header(ApiHeaders.CORRELATION_ID, "cucumber-it")
                .body(paymentBody)
                .when()
                .post("/api/v1/payments");
    }

    private static String paymentBody(String amount) {
        return "{\"customerId\":2,\"merchantId\":2,\"paymentMethodId\":3,\"amount\":"
                + amount
                + ",\"currency\":\"GBP\",\"description\":\"Cucumber API integration test\"}";
    }
}
