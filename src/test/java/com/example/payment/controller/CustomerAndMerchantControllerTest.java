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

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.head;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.payment.dto.CustomerResponse;
import com.example.payment.dto.MerchantResponse;
import com.example.payment.entity.CustomerStatus;
import com.example.payment.entity.MerchantStatus;
import com.example.payment.exception.ConflictException;
import com.example.payment.exception.PreconditionFailedException;
import com.example.payment.service.CustomerService;
import com.example.payment.service.MerchantService;
import com.example.payment.service.PaymentMethodService;
import java.math.BigDecimal;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/**
 * {@code @WebMvcTest} of the customer, payment-method and merchant controllers: validation groups,
 * HEAD, conditional requests and error mapping.
 */
@WebMvcTest({CustomerController.class, MerchantController.class, PaymentMethodController.class})
class CustomerAndMerchantControllerTest {

    @Autowired private MockMvc mvc;
    @MockitoBean private CustomerService customerService;
    @MockitoBean private MerchantService merchantService;
    @MockitoBean private PaymentMethodService paymentMethodService;

    private static CustomerResponse customer(long version) {
        return new CustomerResponse(1L, "Test", "t@example.com", null, "IN", CustomerStatus.ACTIVE, version,
                Instant.EPOCH, Instant.EPOCH, "system", "system", null);
    }

    @Test
    void headChecksEmail() throws Exception {
        when(customerService.existsByEmail("a@example.com")).thenReturn(true);
        mvc.perform(head("/api/v1/customers").param("email", "a@example.com")).andExpect(status().isOk());
        mvc.perform(head("/api/v1/customers").param("email", "b@example.com")).andExpect(status().isNotFound());
    }

    @Test
    void createAndConflict() throws Exception {
        String body = "{\"fullName\":\"A\",\"email\":\"a@example.com\",\"countryCode\":\"IN\"}";
        when(customerService.create(any())).thenReturn(customer(0));
        mvc.perform(post("/api/v1/customers").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated()).andExpect(header().string("Location", "http://localhost/api/v1/customers/1"));
        when(customerService.create(any())).thenThrow(new ConflictException("A customer with this e-mail already exists"));
        mvc.perform(post("/api/v1/customers").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.type").value("urn:problem-type:conflict"));
    }

    @Test
    void getSupports304AndPutPassesIfMatch() throws Exception {
        when(customerService.get(1L, true)).thenReturn(customer(2));
        mvc.perform(get("/api/v1/customers/1").param("expand", "paymentMethods").header("If-None-Match", "\"2\""))
                .andExpect(status().isNotModified());
        when(customerService.replace(eq(1L), any(), eq(1L))).thenThrow(new PreconditionFailedException("stale"));
        mvc.perform(put("/api/v1/customers/1").header("If-Match", "\"1\"").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fullName\":\"A\",\"email\":\"a@example.com\",\"countryCode\":\"IN\"}"))
                .andExpect(status().isPreconditionFailed());
    }

    @Test
    void customerSortWhitelistAndDelete() throws Exception {
        mvc.perform(get("/api/v1/customers").param("sort", "password")).andExpect(status().isBadRequest());
        mvc.perform(get("/api/v1/customers/1/payments").param("sort", "secret,desc")).andExpect(status().isBadRequest());
        mvc.perform(delete("/api/v1/customers/4")).andExpect(status().isNoContent());
    }

    @Test
    void bulkStatusValidatesListElements() throws Exception {
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch("/api/v1/customers/status")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"ids\":[0,null],\"status\":\"ACTIVE\"}"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(customerService);
    }

    @Test
    void merchantValidationGroups() throws Exception {
        String createBody = """
                {"merchantCode":"MER-SHOP001","name":"Shop","categoryCode":"5411","countryCode":"IN",
                 "settlementCurrency":"INR","feeRate":0.0100}""";
        when(merchantService.create(any())).thenReturn(new MerchantResponse(1001L, "MER-SHOP001", "Shop", "5411", "IN",
                "INR", new BigDecimal("0.0100"), MerchantStatus.ACTIVE, 0L, Instant.EPOCH, Instant.EPOCH));
        mvc.perform(post("/api/v1/merchants").contentType(MediaType.APPLICATION_JSON).content(createBody))
                .andExpect(status().isCreated());
        // the same body on PUT violates the Update group: merchantCode present, status missing
        mvc.perform(put("/api/v1/merchants/1").contentType(MediaType.APPLICATION_JSON).content(createBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.length()").value(2));
    }

    @Test
    void paymentMethodRejectsCardNumbers() throws Exception {
        mvc.perform(post("/api/v1/customers/1/payment-methods").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"type\":\"CARD\",\"token\":\"4111111111111111\",\"brand\":\"VISA\",\"last4\":\"1111\","
                                + "\"expiryMonth\":12,\"expiryYear\":2099}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("token"));
        verifyNoInteractions(paymentMethodService);
        when(paymentMethodService.setEnabled(eq(1L), eq(2L), anyBoolean())).thenReturn(null);
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .patch("/api/v1/customers/1/payment-methods/2")
                        .contentType("application/merge-patch+json").content("{\"enabled\":false}"))
                .andExpect(status().isOk());
    }
}
