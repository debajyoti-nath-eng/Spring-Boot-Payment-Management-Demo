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

import com.example.payment.dto.BulkOperationResult;
import com.example.payment.dto.PaymentMethodPatchRequest;
import com.example.payment.dto.PaymentMethodRequest;
import com.example.payment.dto.PaymentMethodResponse;
import com.example.payment.service.PaymentMethodService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.List;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

/**
 * <b>Nested resource</b>: payment methods live under their customer,
 * {@code /api/v1/customers/{customerId}/payment-methods}. Both path variables are checked, so one customer
 * can never read or change another customer's methods.
 *
 * <p>No endpoint accepts or returns a card number; see {@link PaymentMethodRequest}.</p>
 */
@RestController
@RequestMapping(path = "/api/v1/customers/{customerId}/payment-methods", produces = MediaType.APPLICATION_JSON_VALUE)
@Tag(name = "Payment Methods")
public class PaymentMethodController {

    private final PaymentMethodService service;

    /**
     * Constructor injection.
     *
     * @param service business logic
     */
    public PaymentMethodController(PaymentMethodService service) {
        this.service = service;
    }

    /**
     * Lists the customer's payment methods (masked).
     *
     * @param customerId customer id
     * @return payment methods
     */
    @Operation(summary = "List a customer's payment methods")
    @ApiResponse(responseCode = "200", description = "Masked payment methods")
    @ApiResponse(responseCode = "404", description = "No such customer")
    @GetMapping
    public List<PaymentMethodResponse> list(@Parameter(example = "1") @PathVariable Long customerId) {
        return service.list(customerId);
    }

    /**
     * Reads one payment method.
     *
     * @param customerId customer id
     * @param id         payment method id
     * @return 200 with {@code ETag}
     */
    @Operation(summary = "Get one payment method")
    @ApiResponse(responseCode = "200", description = "Found")
    @ApiResponse(responseCode = "404", description = "No such payment method for this customer")
    @GetMapping("/{id}")
    public ResponseEntity<PaymentMethodResponse> get(@Parameter(example = "1") @PathVariable Long customerId,
                                                     @Parameter(example = "1") @PathVariable Long id) {
        PaymentMethodResponse method = service.get(customerId, id);
        return ResponseEntity.ok().eTag(ETags.of(method.version())).body(method);
    }

    /**
     * Registers a tokenised payment method.
     *
     * @param customerId customer id
     * @param request    validated body (token, never a card number)
     * @return 201 with {@code Location}
     */
    @Operation(summary = "Add a tokenised payment method",
            description = "Send a vault token (tok_...), never a card number. The customer's ETag changes too (OPTIMISTIC_FORCE_INCREMENT).")
    @ApiResponse(responseCode = "201", description = "Created")
    @ApiResponse(responseCode = "400", description = "Validation failed (e.g. expired card, missing brand)")
    @ApiResponse(responseCode = "404", description = "No such customer")
    @ApiResponse(responseCode = "409", description = "Token already registered")
    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<PaymentMethodResponse> add(@Parameter(example = "1") @PathVariable Long customerId,
                                                     @Valid @RequestBody PaymentMethodRequest request) {
        PaymentMethodResponse created = service.add(customerId, request);
        URI location = ServletUriComponentsBuilder.fromCurrentRequest().path("/{id}").buildAndExpand(created.id()).toUri();
        return ResponseEntity.created(location).eTag(ETags.of(created.version())).body(created);
    }

    /**
     * Makes a method the default (idempotent PUT on a sub-resource).
     *
     * @param customerId customer id
     * @param id         payment method id
     * @return the updated method
     */
    @Operation(summary = "Make a payment method the default", description = "Bulk JPQL UPDATE clears the flag on the others.")
    @ApiResponse(responseCode = "200", description = "Updated")
    @ApiResponse(responseCode = "404", description = "No such payment method")
    @ApiResponse(responseCode = "409", description = "Payment method is disabled")
    @PutMapping("/{id}/default")
    public PaymentMethodResponse makeDefault(@Parameter(example = "1") @PathVariable Long customerId,
                                             @Parameter(example = "2") @PathVariable Long id) {
        return service.makeDefault(customerId, id);
    }

    /**
     * Enables or disables a payment method.
     *
     * @param customerId customer id
     * @param id         payment method id
     * @param request    new enabled flag
     * @return the updated method
     */
    @Operation(summary = "Enable or disable a payment method (PATCH)")
    @ApiResponse(responseCode = "200", description = "Updated")
    @ApiResponse(responseCode = "404", description = "No such payment method")
    @PatchMapping(path = "/{id}", consumes = {MediaType.APPLICATION_JSON_VALUE, ApiHeaders.MERGE_PATCH_JSON})
    public PaymentMethodResponse patch(@Parameter(example = "1") @PathVariable Long customerId,
                                       @Parameter(example = "2") @PathVariable Long id,
                                       @Valid @RequestBody PaymentMethodPatchRequest request) {
        return service.setEnabled(customerId, id, request.enabled());
    }

    /**
     * Deletes an unused payment method.
     *
     * @param customerId customer id
     * @param id         payment method id
     * @return 204
     */
    @Operation(summary = "Delete an unused payment method")
    @ApiResponse(responseCode = "204", description = "Deleted")
    @ApiResponse(responseCode = "404", description = "No such payment method")
    @ApiResponse(responseCode = "409", description = "Used by payments; disable it instead")
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@Parameter(example = "1") @PathVariable Long customerId,
                                       @Parameter(example = "2") @PathVariable Long id) {
        service.delete(customerId, id);
        return ResponseEntity.noContent().build();
    }

    /**
     * Deletes all expired, unused cards of the customer ({@code DELETE ...?expired=true}).
     *
     * @param customerId customer id
     * @param expired    always {@code true} (selects this mapping)
     * @return number deleted
     */
    @Operation(summary = "Delete expired unused cards", description = "JPQL bulk DELETE with a NOT EXISTS subquery. Call with ?expired=true.")
    @ApiResponse(responseCode = "200", description = "Number deleted")
    @ApiResponse(responseCode = "404", description = "No such customer")
    @DeleteMapping(params = "expired=true")
    public BulkOperationResult deleteExpired(@Parameter(example = "3") @PathVariable Long customerId,
                                             @Parameter(description = "Must be true", example = "true")
                                             @RequestParam boolean expired) {
        return service.deleteExpired(customerId);
    }
}
