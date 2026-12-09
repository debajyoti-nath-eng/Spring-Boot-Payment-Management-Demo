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

import com.example.payment.dto.RefundRequest;
import com.example.payment.dto.RefundResponse;
import com.example.payment.service.RefundService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Pattern;
import java.net.URI;
import java.util.List;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

/**
 * Nested resource {@code /api/v1/payments/{paymentId}/refunds}: full and partial refunds.
 */
@RestController
@RequestMapping(path = "/api/v1/payments/{paymentId}/refunds", produces = MediaType.APPLICATION_JSON_VALUE)
@Tag(name = "Refunds")
public class RefundController {

    private final RefundService refundService;

    /**
     * Constructor injection.
     *
     * @param refundService business logic
     */
    public RefundController(RefundService refundService) {
        this.refundService = refundService;
    }

    /**
     * Refunds a captured or settled payment, idempotently.
     *
     * @param paymentId      payment id
     * @param idempotencyKey required client key
     * @param request        amount (optional) and reason
     * @return 201 with {@code Location}, or 200 with {@code Idempotent-Replayed: true}
     */
    @Operation(summary = "Refund a payment (idempotent)",
            description = "Omit amount to refund everything still refundable. REPEATABLE_READ transaction plus a pessimistic lock.")
    @ApiResponse(responseCode = "201", description = "Refund created")
    @ApiResponse(responseCode = "200", description = "Replay of an earlier request with the same Idempotency-Key")
    @ApiResponse(responseCode = "400", description = "Validation failed or Idempotency-Key missing/invalid")
    @ApiResponse(responseCode = "404", description = "No such payment")
    @ApiResponse(responseCode = "409", description = "Payment not refundable or amount too high")
    @ApiResponse(responseCode = "422", description = "Idempotency-Key reused for a different refund")
    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<RefundResponse> refund(
            @Parameter(example = "2") @PathVariable Long paymentId,
            @Parameter(description = "8-64 letters, digits, '-' or '_'", example = "refund-2026-12-0001")
            @RequestHeader(ApiHeaders.IDEMPOTENCY_KEY) @Pattern(regexp = ApiHeaders.IDEMPOTENCY_KEY_PATTERN) String idempotencyKey,
            @Valid @RequestBody RefundRequest request) {
        RefundService.RefundResult result = refundService.refund(paymentId, request, idempotencyKey);
        RefundResponse r = result.refund();
        if (result.replayed()) {
            return ResponseEntity.ok().header(ApiHeaders.IDEMPOTENT_REPLAYED, "true").body(r);
        }
        URI location = ServletUriComponentsBuilder.fromCurrentRequest().path("/{id}").buildAndExpand(r.id()).toUri();
        return ResponseEntity.created(location).body(r);
    }

    /**
     * Refunds of a payment.
     *
     * @param paymentId payment id
     * @return refunds
     */
    @Operation(summary = "List the refunds of a payment")
    @ApiResponse(responseCode = "200", description = "Refunds")
    @ApiResponse(responseCode = "404", description = "No such payment")
    @GetMapping
    public List<RefundResponse> list(@Parameter(example = "1") @PathVariable Long paymentId) {
        return refundService.list(paymentId);
    }

    /**
     * One refund.
     *
     * @param paymentId payment id
     * @param refundId  refund id
     * @return the refund
     */
    @Operation(summary = "Get one refund")
    @ApiResponse(responseCode = "200", description = "Found")
    @ApiResponse(responseCode = "404", description = "No such refund for this payment")
    @GetMapping("/{refundId}")
    public RefundResponse get(@Parameter(example = "1") @PathVariable Long paymentId,
                              @Parameter(example = "1") @PathVariable Long refundId) {
        return refundService.get(paymentId, refundId);
    }
}
