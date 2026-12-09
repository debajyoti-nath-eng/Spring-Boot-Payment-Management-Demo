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

import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.head;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.payment.dto.PaymentResponse;
import com.example.payment.entity.PaymentStatus;
import com.example.payment.exception.InvalidPaymentStateException;
import com.example.payment.exception.PaymentDeclinedException;
import com.example.payment.exception.PreconditionRequiredException;
import com.example.payment.exception.ResourceNotFoundException;
import com.example.payment.service.LedgerService;
import com.example.payment.service.PaymentService;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.LinkedHashSet;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/**
 * <b>{@code @WebMvcTest}</b>: starts only the web layer (this controller, the {@code @ControllerAdvice},
 * filters, Jackson and validation) with <b>{@code @MockitoBean}</b> services. It verifies the HTTP contract:
 * status codes, headers, JSON and problem details, without a database.
 */
@WebMvcTest(PaymentController.class)
class PaymentControllerTest {

    private static final String BODY = """
            {"customerId":1,"merchantId":1,"paymentMethodId":1,"amount":10.50,"currency":"INR"}""";

    @Autowired private MockMvc mvc;
    @MockitoBean private PaymentService paymentService;
    @MockitoBean private LedgerService ledgerService;

    private static PaymentResponse payment(long id, PaymentStatus status, long version) {
        return new PaymentResponse(id, "PAY-X", 1L, "Test", 1L, "Shop", 1L, "VISA **** 4242",
                new BigDecimal("10.50"), "INR", BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, status, null, null,
                null, null, null, null, version, Instant.EPOCH, Instant.EPOCH);
    }

    @Test
    void createReturns201WithLocationAndEtag() throws Exception {
        when(paymentService.create(any(), eq("order-0001")))
                .thenReturn(new PaymentService.CreateResult(payment(1001, PaymentStatus.INITIATED, 0), false));
        mvc.perform(post("/api/v1/payments").contentType(MediaType.APPLICATION_JSON).content(BODY)
                        .header(ApiHeaders.IDEMPOTENCY_KEY, "order-0001").header(ApiHeaders.CORRELATION_ID, "abc-123"))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", "http://localhost/api/v1/payments/1001"))
                .andExpect(header().string("ETag", "\"0\""))
                .andExpect(header().string(ApiHeaders.CORRELATION_ID, "abc-123"))
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.status").value("INITIATED"));
    }

    @Test
    void replayReturns200WithReplayHeader() throws Exception {
        when(paymentService.create(any(), eq("order-0001")))
                .thenReturn(new PaymentService.CreateResult(payment(1001, PaymentStatus.INITIATED, 0), true));
        mvc.perform(post("/api/v1/payments").contentType(MediaType.APPLICATION_JSON).content(BODY)
                        .header(ApiHeaders.IDEMPOTENCY_KEY, "order-0001"))
                .andExpect(status().isOk())
                .andExpect(header().string(ApiHeaders.IDEMPOTENT_REPLAYED, "true"));
    }

    @Test
    void missingOrInvalidIdempotencyKeyIs400() throws Exception {
        mvc.perform(post("/api/v1/payments").contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Required header 'Idempotency-Key' is not present."));
        mvc.perform(post("/api/v1/payments").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"amount\":0,\"currency\":\"rupee\"}").header(ApiHeaders.IDEMPOTENCY_KEY, "bad key"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.type").value("urn:problem-type:validation-error"))
                .andExpect(jsonPath("$.errors[*].field", hasItem("idempotencyKey")))
                .andExpect(jsonPath("$.errors[*].field", hasItem("currency")))
                .andExpect(jsonPath("$.errors[*].field", hasItem("customerId")));
        verifyNoInteractions(paymentService);
    }

    @Test
    void conditionalGetReturns304() throws Exception {
        when(paymentService.get(2L)).thenReturn(payment(2, PaymentStatus.CAPTURED, 3));
        mvc.perform(get("/api/v1/payments/2")).andExpect(status().isOk()).andExpect(header().string("ETag", "\"3\""));
        mvc.perform(get("/api/v1/payments/2").header("If-None-Match", "\"3\"")).andExpect(status().isNotModified());
    }

    @Test
    void headAndOptionsExposeStatusAndActions() throws Exception {
        when(paymentService.status(4L)).thenReturn(PaymentStatus.AUTHORIZED);
        when(paymentService.allowedActions(4L)).thenReturn(new LinkedHashSet<>(List.of("capture", "cancel")));
        mvc.perform(head("/api/v1/payments/4"))
                .andExpect(status().isOk())
                .andExpect(header().string(ApiHeaders.PAYMENT_STATUS, "AUTHORIZED"))
                .andExpect(header().string(ApiHeaders.ALLOWED_ACTIONS, "capture,cancel"));
        mvc.perform(options("/api/v1/payments/4"))
                .andExpect(status().isOk())
                .andExpect(header().string("Allow", "GET,HEAD,PATCH,OPTIONS"));
        when(paymentService.status(5L)).thenReturn(PaymentStatus.INITIATED);
        mvc.perform(options("/api/v1/payments/5"))
                .andExpect(header().string("Allow", "GET,HEAD,PATCH,DELETE,OPTIONS"));
    }

    @Test
    void searchValidatesSortAndRanges() throws Exception {
        when(paymentService.search(any(), any())).thenReturn(new com.example.payment.dto.PageResponse<>(
                List.of(payment(1, PaymentStatus.CAPTURED, 0)), 0, 20, 1, 1, true, true, "createdAt: DESC"));
        mvc.perform(get("/api/v1/payments").param("status", "CAPTURED").param("from", "2026-11-01T00:00:00Z"))
                .andExpect(status().isOk())
                .andExpect(header().string(ApiHeaders.TOTAL_COUNT, "1"))
                .andExpect(jsonPath("$.content", hasSize(1)));
        mvc.perform(get("/api/v1/payments").param("sort", "customer.fullName"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.type").value("urn:problem-type:invalid-request"));
        mvc.perform(get("/api/v1/payments").param("from", "2026-12-01T00:00:00Z").param("to", "2026-11-01T00:00:00Z"))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/api/v1/payments").param("status", "NOPE")).andExpect(status().isBadRequest());
    }

    @Test
    void businessErrorsMapToProblemDetails() throws Exception {
        when(paymentService.authorize(7L)).thenThrow(new PaymentDeclinedException("Payment declined: Card expired"));
        mvc.perform(post("/api/v1/payments/7/authorize"))
                .andExpect(status().isPaymentRequired())
                .andExpect(header().string("Content-Type", "application/problem+json"))
                .andExpect(jsonPath("$.type").value("urn:problem-type:payment-declined"))
                .andExpect(jsonPath("$.correlationId").exists());

        when(paymentService.capture(eq(8L), isNull())).thenThrow(new InvalidPaymentStateException("Cannot capture"));
        mvc.perform(post("/api/v1/payments/8/capture")).andExpect(status().isConflict());

        when(paymentService.get(9L)).thenThrow(new ResourceNotFoundException("Payment 9 not found"));
        mvc.perform(get("/api/v1/payments/9")).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("Payment 9 not found"));

        when(paymentService.patch(eq(2L), any(), isNull())).thenThrow(new PreconditionRequiredException("If-Match"));
        mvc.perform(patch("/api/v1/payments/2").contentType(MediaType.APPLICATION_JSON).content("{\"description\":\"x\"}"))
                .andExpect(status().isPreconditionRequired());
        mvc.perform(patch("/api/v1/payments/2").contentType(MediaType.APPLICATION_JSON).header("If-Match", "\"x\"")
                        .content("{\"description\":\"x\"}"))
                .andExpect(status().isPreconditionFailed());

        when(paymentService.settle(3L)).thenThrow(new IllegalStateException("boom: internal detail"));
        mvc.perform(post("/api/v1/payments/3/settle")).andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.detail").value("An unexpected error occurred. Quote the correlationId when reporting it."));
    }

    @Test
    void bulkEndpointsValidateParameters() throws Exception {
        mvc.perform(post("/api/v1/payments/expirations").param("olderThanHours", "0")).andExpect(status().isBadRequest());
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete("/api/v1/payments")
                .param("olderThanDays", "99999")).andExpect(status().isBadRequest());
        mvc.perform(get("/api/v1/payments/x")).andExpect(status().isBadRequest());
        mvc.perform(post("/api/v1/payments").contentType(MediaType.TEXT_PLAIN).content("x")
                .header(ApiHeaders.IDEMPOTENCY_KEY, "order-0001")).andExpect(status().isUnsupportedMediaType());
    }
}
