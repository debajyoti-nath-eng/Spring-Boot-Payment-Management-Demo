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
import com.example.payment.dto.CancelRequest;
import com.example.payment.dto.CaptureRequest;
import com.example.payment.dto.LedgerTransactionResponse;
import com.example.payment.dto.PageResponse;
import com.example.payment.dto.PaymentPatchRequest;
import com.example.payment.dto.PaymentRequest;
import com.example.payment.dto.PaymentResponse;
import com.example.payment.entity.PaymentStatus;
import com.example.payment.exception.InvalidRequestException;
import com.example.payment.service.LedgerService;
import com.example.payment.service.PaymentSearchCriteria;
import com.example.payment.service.PaymentService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.enums.ParameterIn;
import io.swagger.v3.oas.annotations.headers.Header;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import java.math.BigDecimal;
import java.net.URI;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

/**
 * REST endpoints for payments: CRUD-style endpoints plus <b>state-transition actions</b>
 * ({@code POST /{id}/authorize}, {@code /capture}, {@code /cancel}, {@code /settle}).
 *
 * <p>Actions are modelled as POST to a sub-resource because they are not idempotent replacements of the
 * resource (PUT) and not partial field edits (PATCH): each one triggers business logic, a ledger entry and
 * possibly a call to the card network.</p>
 *
 * <p><b>Headers in use:</b> {@code Idempotency-Key} (required on create), {@code X-Correlation-Id}
 * (optional, echoed), {@code If-Match} (required on PATCH), {@code If-None-Match} (conditional GET),
 * {@code Location}, {@code ETag}, {@code Allow} and {@code X-Allowed-Actions} (OPTIONS), and
 * {@code X-Payment-Status} (HEAD).</p>
 */
@RestController
@RequestMapping(path = "/api/v1/payments", produces = MediaType.APPLICATION_JSON_VALUE)
@Tag(name = "Payments")
public class PaymentController {

    private static final Set<String> SORTABLE = Set.of("id", "amount", "currency", "status", "createdAt", "updatedAt");

    private final PaymentService paymentService;
    private final LedgerService ledgerService;

    /**
     * Constructor injection.
     *
     * @param paymentService business logic
     * @param ledgerService  ledger queries
     */
    public PaymentController(PaymentService paymentService, LedgerService ledgerService) {
        this.paymentService = paymentService;
        this.ledgerService = ledgerService;
    }

    /**
     * Creates a payment, idempotently.
     *
     * @param idempotencyKey required client key; repeat it to retry safely
     * @param correlationId  optional correlation id (handled by {@code CorrelationIdFilter}, declared here
     *                       for the API documentation)
     * @param request        validated body
     * @return 201 with {@code Location} for a new payment, or 200 with {@code Idempotent-Replayed: true}
     */
    @Operation(summary = "Create a payment (idempotent)",
            description = "Requires an Idempotency-Key header. Repeating the same request with the same key returns the "
                    + "original payment (200, Idempotent-Replayed: true); a different body with the same key returns 422.")
    @ApiResponse(responseCode = "201", description = "Created (status INITIATED)",
            headers = @Header(name = HttpHeaders.LOCATION, description = "URL of the new payment"))
    @ApiResponse(responseCode = "200", description = "Replay of an earlier request with the same Idempotency-Key",
            headers = @Header(name = ApiHeaders.IDEMPOTENT_REPLAYED, description = "true"))
    @ApiResponse(responseCode = "400", description = "Validation failed or Idempotency-Key missing/invalid")
    @ApiResponse(responseCode = "422", description = "Unknown or unusable customer, merchant or payment method; or key reused")
    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<PaymentResponse> create(
            @Parameter(description = "8-64 letters, digits, '-' or '_'; unique per payment", example = "order-2026-12-0001")
            @RequestHeader(ApiHeaders.IDEMPOTENCY_KEY) @Pattern(regexp = ApiHeaders.IDEMPOTENCY_KEY_PATTERN) String idempotencyKey,
            @Parameter(description = "Optional; echoed in the response and in error bodies", example = "checkout-7f3a")
            @RequestHeader(value = ApiHeaders.CORRELATION_ID, required = false) String correlationId,
            @Valid @RequestBody PaymentRequest request) {
        PaymentService.CreateResult result = paymentService.create(request, idempotencyKey);
        PaymentResponse p = result.payment();
        if (result.replayed()) {
            return ResponseEntity.ok().header(ApiHeaders.IDEMPOTENT_REPLAYED, "true").eTag(ETags.of(p.version())).body(p);
        }
        URI location = ServletUriComponentsBuilder.fromCurrentRequest().path("/{id}").buildAndExpand(p.id()).toUri();
        return ResponseEntity.created(location).eTag(ETags.of(p.version())).body(p);
    }

    /**
     * Searches payments with optional filters, paging and sorting.
     *
     * @param status     status
     * @param customerId customer id
     * @param merchantId merchant id
     * @param currency   currency
     * @param minAmount  minimum amount
     * @param maxAmount  maximum amount
     * @param from       created at or after (ISO-8601)
     * @param to         created before (ISO-8601)
     * @param pageable   page, size and sort
     * @return one page with {@code X-Total-Count}
     */
    @Operation(summary = "Search payments",
            description = "JPQL with fetch joins, eight optional filters and a separate countQuery. "
                    + "Sort by id, amount, currency, status, createdAt or updatedAt.")
    @ApiResponse(responseCode = "200", description = "One page")
    @ApiResponse(responseCode = "400", description = "Invalid filter, range or sort")
    @GetMapping
    @SuppressWarnings("java:S107")   // one request parameter per filter is the clearest REST signature
    public ResponseEntity<PageResponse<PaymentResponse>> search(
            @Parameter(example = "CAPTURED") @RequestParam(required = false) PaymentStatus status,
            @Parameter(example = "1") @RequestParam(required = false) Long customerId,
            @Parameter(example = "1") @RequestParam(required = false) Long merchantId,
            @Parameter(example = "INR") @RequestParam(required = false) String currency,
            @Parameter(example = "100.00") @RequestParam(required = false) BigDecimal minAmount,
            @Parameter(example = "5000.00") @RequestParam(required = false) BigDecimal maxAmount,
            @Parameter(example = "2026-11-01T00:00:00Z")
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
            @Parameter(example = "2026-12-01T00:00:00Z")
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to,
            @ParameterObject @PageableDefault(sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable) {
        SortWhitelist.check(pageable.getSort(), SORTABLE);
        if (minAmount != null && maxAmount != null && minAmount.compareTo(maxAmount) > 0) {
            throw new InvalidRequestException("minAmount must not be greater than maxAmount");
        }
        if (from != null && to != null && !from.isBefore(to)) {
            throw new InvalidRequestException("from must be before to");
        }
        PageResponse<PaymentResponse> page = paymentService.search(
                new PaymentSearchCriteria(status, customerId, merchantId, currency, minAmount, maxAmount, from, to), pageable);
        return ResponseEntity.ok().header(ApiHeaders.TOTAL_COUNT, String.valueOf(page.totalElements())).body(page);
    }

    /**
     * Reads one payment. Supports conditional GET.
     *
     * @param id          payment id
     * @param ifNoneMatch optional ETag the client already has
     * @return 200 with {@code ETag}, or 304
     */
    @Operation(summary = "Get a payment", description = "Three fetch joins load customer, merchant and payment method in one SELECT.")
    @ApiResponse(responseCode = "200", description = "Found")
    @ApiResponse(responseCode = "304", description = "Not modified")
    @ApiResponse(responseCode = "404", description = "No such payment")
    @GetMapping("/{id}")
    public ResponseEntity<PaymentResponse> get(
            @Parameter(example = "2") @PathVariable Long id,
            @RequestHeader(value = HttpHeaders.IF_NONE_MATCH, required = false) String ifNoneMatch) {
        PaymentResponse p = paymentService.get(id);
        if (ETags.matches(ifNoneMatch, p.version())) {
            return ResponseEntity.status(HttpStatus.NOT_MODIFIED).eTag(ETags.of(p.version())).build();
        }
        return ResponseEntity.ok().eTag(ETags.of(p.version())).body(p);
    }

    /**
     * <b>Explicit HEAD</b>: status and allowed actions in headers, no body. Cheaper than GET for polling.
     *
     * @param id payment id
     * @return 200 with {@code X-Payment-Status} and {@code X-Allowed-Actions}, or 404
     */
    @Operation(summary = "Payment status in headers (HEAD)")
    @ApiResponse(responseCode = "200", description = "Exists",
            headers = {@Header(name = ApiHeaders.PAYMENT_STATUS, description = "Current status"),
                       @Header(name = ApiHeaders.ALLOWED_ACTIONS, description = "Allowed actions")})
    @ApiResponse(responseCode = "404", description = "No such payment")
    @RequestMapping(path = "/{id}", method = RequestMethod.HEAD)
    public ResponseEntity<Void> head(@Parameter(example = "2") @PathVariable Long id) {
        PaymentStatus status = paymentService.status(id);
        return ResponseEntity.ok()
                .header(ApiHeaders.PAYMENT_STATUS, status.name())
                .header(ApiHeaders.ALLOWED_ACTIONS, String.join(",", paymentService.allowedActions(id)))
                .build();
    }

    /**
     * <b>Explicit OPTIONS</b>: which HTTP methods and which state-transition actions are possible right now.
     *
     * @param id payment id
     * @return 200 with {@code Allow} and {@code X-Allowed-Actions}
     */
    @Operation(summary = "Allowed methods and actions (OPTIONS)",
            description = "Allow lists the HTTP methods; X-Allowed-Actions lists the actions valid in the current status.")
    @ApiResponse(responseCode = "200", description = "Allowed methods and actions",
            headers = {@Header(name = HttpHeaders.ALLOW, description = "HTTP methods"),
                       @Header(name = ApiHeaders.ALLOWED_ACTIONS, description = "e.g. capture,cancel")})
    @ApiResponse(responseCode = "404", description = "No such payment")
    @RequestMapping(path = "/{id}", method = RequestMethod.OPTIONS)
    public ResponseEntity<Void> options(@Parameter(example = "4") @PathVariable Long id) {
        Set<String> actions = paymentService.allowedActions(id);
        boolean deletable = paymentService.status(id) == PaymentStatus.INITIATED;
        List<HttpMethod> methods = deletable
                ? List.of(HttpMethod.GET, HttpMethod.HEAD, HttpMethod.PATCH, HttpMethod.DELETE, HttpMethod.OPTIONS)
                : List.of(HttpMethod.GET, HttpMethod.HEAD, HttpMethod.PATCH, HttpMethod.OPTIONS);
        return ResponseEntity.ok()
                .allow(methods.toArray(HttpMethod[]::new))
                .header(ApiHeaders.ALLOWED_ACTIONS, String.join(",", actions))
                .build();
    }

    /**
     * Reads a payment by its public reference ({@code @NamedQuery}).
     *
     * @param paymentRef public reference
     * @return the payment
     */
    @Operation(summary = "Get a payment by reference", description = "Runs the JPA @NamedQuery Payment.findByPaymentRef.")
    @ApiResponse(responseCode = "200", description = "Found")
    @ApiResponse(responseCode = "404", description = "No such payment")
    @GetMapping("/reference/{paymentRef}")
    public PaymentResponse getByRef(@Parameter(example = "PAY-SEED-0001") @PathVariable String paymentRef) {
        return paymentService.getByRef(paymentRef);
    }

    /**
     * Counts payments in a status ({@code @NamedQuery}).
     *
     * @param status status
     * @return the count
     */
    @Operation(summary = "Count payments in a status", description = "Runs the JPA @NamedQuery Payment.countByStatus.")
    @GetMapping("/count")
    public long count(@Parameter(example = "CAPTURED") @RequestParam PaymentStatus status) {
        return paymentService.countByStatus(status);
    }

    /**
     * Changes the description. {@code If-Match} is required.
     *
     * @param id      payment id
     * @param ifMatch required ETag
     * @param request new description
     * @return 200 with the new {@code ETag}
     */
    @Operation(summary = "Update the description (PATCH, If-Match required)")
    @ApiResponse(responseCode = "200", description = "Updated")
    @ApiResponse(responseCode = "404", description = "No such payment")
    @ApiResponse(responseCode = "412", description = "If-Match does not match the current ETag")
    @ApiResponse(responseCode = "428", description = "If-Match header missing")
    @PatchMapping(path = "/{id}", consumes = {MediaType.APPLICATION_JSON_VALUE, ApiHeaders.MERGE_PATCH_JSON})
    public ResponseEntity<PaymentResponse> patch(
            @Parameter(example = "2") @PathVariable Long id,
            @Parameter(in = ParameterIn.HEADER, description = "ETag from GET, e.g. \"0\"", example = "\"0\"")
            @RequestHeader(value = HttpHeaders.IF_MATCH, required = false) String ifMatch,
            @Valid @RequestBody PaymentPatchRequest request) {
        PaymentResponse p = paymentService.patch(id, request, ETags.parseIfMatch(ifMatch));
        return ResponseEntity.ok().eTag(ETags.of(p.version())).body(p);
    }

    /**
     * Deletes a payment that is still INITIATED.
     *
     * @param id payment id
     * @return 204
     */
    @Operation(summary = "Delete an INITIATED payment")
    @ApiResponse(responseCode = "204", description = "Deleted")
    @ApiResponse(responseCode = "404", description = "No such payment")
    @ApiResponse(responseCode = "409", description = "Not INITIATED (cancel it instead)")
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@Parameter(example = "5") @PathVariable Long id) {
        paymentService.delete(id);
        return ResponseEntity.noContent().build();
    }

    /**
     * Action: INITIATED to AUTHORIZED.
     *
     * @param id payment id
     * @return the authorized payment
     */
    @Operation(summary = "Authorize (INITIATED -> AUTHORIZED)",
            description = "Calls the simulated card network. A decline is stored as FAILED (REQUIRES_NEW transaction) and returns 402.")
    @ApiResponse(responseCode = "200", description = "Authorized")
    @ApiResponse(responseCode = "402", description = "Declined; the payment is now FAILED")
    @ApiResponse(responseCode = "404", description = "No such payment")
    @ApiResponse(responseCode = "409", description = "Not INITIATED")
    @PostMapping("/{id}/authorize")
    public ResponseEntity<PaymentResponse> authorize(@Parameter(example = "5") @PathVariable Long id) {
        PaymentResponse p = paymentService.authorize(id);
        return ResponseEntity.ok().eTag(ETags.of(p.version())).body(p);
    }

    /**
     * Action: AUTHORIZED to CAPTURED (full or partial).
     *
     * @param id      payment id
     * @param request optional body with a partial amount
     * @return the captured payment
     */
    @Operation(summary = "Capture (AUTHORIZED -> CAPTURED)",
            description = "Omit the body for a full capture. Runs under a pessimistic row lock (SELECT ... FOR UPDATE).")
    @ApiResponse(responseCode = "200", description = "Captured")
    @ApiResponse(responseCode = "404", description = "No such payment")
    @ApiResponse(responseCode = "409", description = "Not AUTHORIZED, amount too high, or row locked")
    @PostMapping("/{id}/capture")
    public ResponseEntity<PaymentResponse> capture(@Parameter(example = "4") @PathVariable Long id,
                                                   @Valid @RequestBody(required = false) CaptureRequest request) {
        PaymentResponse p = paymentService.capture(id, request);
        return ResponseEntity.ok().eTag(ETags.of(p.version())).body(p);
    }

    /**
     * Action: INITIATED/AUTHORIZED to CANCELLED.
     *
     * @param id      payment id
     * @param request optional reason
     * @return the cancelled payment
     */
    @Operation(summary = "Cancel (INITIATED/AUTHORIZED -> CANCELLED)", description = "Voids an authorization (VOID ledger entry).")
    @ApiResponse(responseCode = "200", description = "Cancelled")
    @ApiResponse(responseCode = "404", description = "No such payment")
    @ApiResponse(responseCode = "409", description = "Already captured or final")
    @PostMapping("/{id}/cancel")
    public ResponseEntity<PaymentResponse> cancel(@Parameter(example = "10") @PathVariable Long id,
                                                  @Valid @RequestBody(required = false) CancelRequest request) {
        PaymentResponse p = paymentService.cancel(id, request);
        return ResponseEntity.ok().eTag(ETags.of(p.version())).body(p);
    }

    /**
     * Action: CAPTURED to SETTLED for one payment.
     *
     * @param id payment id
     * @return the settled payment
     */
    @Operation(summary = "Settle one payment (CAPTURED -> SETTLED)")
    @ApiResponse(responseCode = "200", description = "Settled")
    @ApiResponse(responseCode = "404", description = "No such payment")
    @ApiResponse(responseCode = "409", description = "Not CAPTURED")
    @PostMapping("/{id}/settle")
    public ResponseEntity<PaymentResponse> settle(@Parameter(example = "2") @PathVariable Long id) {
        PaymentResponse p = paymentService.settle(id);
        return ResponseEntity.ok().eTag(ETags.of(p.version())).body(p);
    }

    /**
     * Ledger entries of a payment (nested read-only resource).
     *
     * @param id payment id
     * @return ledger entries in order
     */
    @Operation(summary = "Ledger transactions of a payment")
    @GetMapping("/{id}/transactions")
    public List<LedgerTransactionResponse> transactions(@Parameter(example = "1") @PathVariable Long id) {
        paymentService.status(id);   // 404 for unknown payments
        return ledgerService.forPayment(id);
    }

    /**
     * Runs the settlement batch (bulk JPQL UPDATE).
     *
     * @return number of payments settled
     */
    @Operation(summary = "Run the settlement batch",
            description = "Settles every payment captured more than payment.settlement.delay-hours ago with one @Modifying UPDATE.")
    @ApiResponse(responseCode = "200", description = "Number settled")
    @PostMapping("/settlements")
    public BulkOperationResult settleBatch() {
        return paymentService.settleBatch();
    }

    /**
     * Expires payments stuck in INITIATED (bulk JPQL UPDATE).
     *
     * @param olderThanHours age limit in hours
     * @return number expired
     */
    @Operation(summary = "Expire stale INITIATED payments", description = "Bulk @Modifying UPDATE to FAILED.")
    @ApiResponse(responseCode = "200", description = "Number expired")
    @ApiResponse(responseCode = "400", description = "olderThanHours out of range")
    @PostMapping("/expirations")
    public BulkOperationResult expire(
            @Parameter(example = "720") @RequestParam(defaultValue = "24") @Min(1) @Max(8760) int olderThanHours) {
        return paymentService.expireStale(olderThanHours);
    }

    /**
     * Purges old FAILED/CANCELLED payments without ledger entries ({@code DELETE} on the collection with a
     * required query parameter; bulk JPQL DELETE).
     *
     * @param olderThanDays age limit in days
     * @return number deleted
     */
    @Operation(summary = "Purge old FAILED/CANCELLED payments", description = "Bulk @Modifying DELETE with NOT EXISTS subqueries.")
    @ApiResponse(responseCode = "200", description = "Number deleted")
    @ApiResponse(responseCode = "400", description = "olderThanDays out of range")
    @DeleteMapping(params = "olderThanDays")
    public BulkOperationResult purge(
            @Parameter(example = "30") @RequestParam @Min(1) @Max(3650) int olderThanDays) {
        return paymentService.purge(olderThanDays);
    }
}
