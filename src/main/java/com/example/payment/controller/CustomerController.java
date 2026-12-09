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
import com.example.payment.dto.BulkStatusRequest;
import com.example.payment.dto.CustomerPatchRequest;
import com.example.payment.dto.CustomerRequest;
import com.example.payment.dto.CustomerResponse;
import com.example.payment.dto.PageResponse;
import com.example.payment.dto.PaymentResponse;
import com.example.payment.entity.CustomerStatus;
import com.example.payment.service.CustomerService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.List;
import java.util.Set;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.data.web.SortDefault;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

/**
 * REST endpoints for customers.
 *
 * <p><b>Spring MVC features shown here</b></p>
 * <ul>
 *   <li><b>{@code @RestController}</b> = {@code @Controller} + {@code @ResponseBody}: return values are written
 *       to the response body as JSON by Jackson.</li>
 *   <li><b>{@code @RequestMapping}</b> at class level sets the base path; <b>{@code @GetMapping},
 *       {@code @PostMapping}, {@code @PutMapping}, {@code @PatchMapping}, {@code @DeleteMapping}</b> map
 *       each HTTP method, and {@code @RequestMapping(method = HEAD)} maps HEAD explicitly.</li>
 *   <li><b>{@code @PathVariable}</b>, <b>{@code @RequestParam}</b> (filters, {@code expand}),
 *       <b>{@code @RequestHeader}</b> ({@code If-Match}, {@code If-None-Match}) and <b>{@code @RequestBody}</b>.</li>
 *   <li><b>{@code ResponseEntity}</b> for status codes (201, 200, 204, 304, 404) and headers ({@code Location},
 *       {@code ETag}, {@code X-Total-Count}).</li>
 *   <li><b>{@code Pageable}</b> from {@code ?page=0&size=20&sort=fullName,asc} and a plain {@link Sort}
 *       from {@code ?sort=amount,desc}.</li>
 *   <li><b>PUT vs PATCH</b>: PUT replaces all editable fields; PATCH (JSON merge patch) changes only the
 *       fields sent.</li>
 * </ul>
 */
@RestController
@RequestMapping(path = "/api/v1/customers", produces = MediaType.APPLICATION_JSON_VALUE)
@Tag(name = "Customers")
public class CustomerController {

    private static final Set<String> SORTABLE = Set.of("id", "fullName", "email", "countryCode", "status", "createdAt");
    private static final Set<String> PAYMENT_SORTABLE = Set.of("id", "amount", "createdAt", "status", "currency");

    private final CustomerService customerService;

    /**
     * Constructor injection.
     *
     * @param customerService business logic
     */
    public CustomerController(CustomerService customerService) {
        this.customerService = customerService;
    }

    /**
     * Searches customers with optional filters, paging and sorting.
     *
     * @param status   optional status filter
     * @param country  optional country filter
     * @param q        optional text matched against name and e-mail
     * @param pageable page, size and sort
     * @return 200 with one page and an {@code X-Total-Count} header
     */
    @Operation(summary = "Search customers",
            description = "JPQL @Query with optional filters and a countQuery. Sort by id, fullName, email, countryCode, status or createdAt.")
    @ApiResponse(responseCode = "200", description = "One page of customers")
    @ApiResponse(responseCode = "400", description = "Invalid filter or sort property")
    @GetMapping
    public ResponseEntity<PageResponse<CustomerResponse>> search(
            @Parameter(example = "ACTIVE") @RequestParam(required = false) CustomerStatus status,
            @Parameter(example = "IN") @RequestParam(required = false) String country,
            @Parameter(description = "Text contained in the name or e-mail", example = "sharma")
            @RequestParam(required = false) String q,
            @ParameterObject @PageableDefault(size = 20, sort = "id") Pageable pageable) {
        SortWhitelist.check(pageable.getSort(), SORTABLE);
        PageResponse<CustomerResponse> page = customerService.search(status, country, q, pageable);
        return ResponseEntity.ok().header(ApiHeaders.TOTAL_COUNT, String.valueOf(page.totalElements())).body(page);
    }

    /**
     * <b>Explicit HEAD</b>: does a customer with this e-mail exist? No body, only the status code. Useful for
     * a sign-up form ("e-mail already registered").
     *
     * @param email e-mail address
     * @return 200 if it exists, 404 otherwise
     */
    @Operation(summary = "Check whether an e-mail is registered (HEAD)")
    @ApiResponse(responseCode = "200", description = "A customer uses this e-mail")
    @ApiResponse(responseCode = "404", description = "No customer uses this e-mail")
    @RequestMapping(method = RequestMethod.HEAD, params = "email")
    public ResponseEntity<Void> existsByEmail(
            @Parameter(example = "aarav.sharma@example.com") @RequestParam String email) {
        return customerService.existsByEmail(email)
                ? ResponseEntity.ok().build()
                : ResponseEntity.notFound().build();
    }

    /**
     * Reads one customer. Supports conditional GET.
     *
     * @param id          customer id
     * @param expand      {@code paymentMethods} to include the payment methods (JPQL fetch join)
     * @param ifNoneMatch optional ETag the client already has
     * @return 200 with body and {@code ETag}, or 304 Not Modified
     */
    @Operation(summary = "Get a customer",
            description = "expand=paymentMethods loads them with a JPQL fetch join. Send If-None-Match to get 304 when unchanged.")
    @ApiResponse(responseCode = "200", description = "Found")
    @ApiResponse(responseCode = "304", description = "Not modified")
    @ApiResponse(responseCode = "404", description = "No such customer")
    @GetMapping("/{id}")
    public ResponseEntity<CustomerResponse> get(
            @Parameter(example = "1") @PathVariable Long id,
            @Parameter(example = "paymentMethods") @RequestParam(required = false) String expand,
            @RequestHeader(value = HttpHeaders.IF_NONE_MATCH, required = false) String ifNoneMatch) {
        CustomerResponse customer = customerService.get(id, "paymentMethods".equals(expand));
        if (ETags.matches(ifNoneMatch, customer.version())) {
            return ResponseEntity.status(HttpStatus.NOT_MODIFIED).eTag(ETags.of(customer.version())).build();
        }
        return ResponseEntity.ok().eTag(ETags.of(customer.version())).body(customer);
    }

    /**
     * Creates a customer.
     *
     * @param request validated body
     * @return 201 with {@code Location} and {@code ETag}
     */
    @Operation(summary = "Create a customer")
    @ApiResponse(responseCode = "201", description = "Created; Location points to the new customer")
    @ApiResponse(responseCode = "400", description = "Validation failed")
    @ApiResponse(responseCode = "409", description = "E-mail already registered")
    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<CustomerResponse> create(@Valid @RequestBody CustomerRequest request) {
        CustomerResponse created = customerService.create(request);
        URI location = ServletUriComponentsBuilder.fromCurrentRequest().path("/{id}").buildAndExpand(created.id()).toUri();
        return ResponseEntity.created(location).eTag(ETags.of(created.version())).body(created);
    }

    /**
     * Replaces a customer's details (PUT).
     *
     * @param id      customer id
     * @param ifMatch optional ETag; if present the update only succeeds when it is current
     * @param request validated body
     * @return 200 with the new {@code ETag}
     */
    @Operation(summary = "Replace a customer (PUT)", description = "Optional If-Match for optimistic locking (412 when stale).")
    @ApiResponse(responseCode = "200", description = "Updated")
    @ApiResponse(responseCode = "404", description = "No such customer")
    @ApiResponse(responseCode = "409", description = "E-mail already registered")
    @ApiResponse(responseCode = "412", description = "If-Match does not match the current ETag")
    @PutMapping(path = "/{id}", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<CustomerResponse> replace(
            @Parameter(example = "1") @PathVariable Long id,
            @Parameter(example = "\"0\"") @RequestHeader(value = HttpHeaders.IF_MATCH, required = false) String ifMatch,
            @Valid @RequestBody CustomerRequest request) {
        CustomerResponse updated = customerService.replace(id, request, ETags.parseIfMatch(ifMatch));
        return ResponseEntity.ok().eTag(ETags.of(updated.version())).body(updated);
    }

    /**
     * Partially updates a customer (PATCH, JSON merge patch).
     *
     * @param id      customer id
     * @param ifMatch optional ETag
     * @param patch   fields to change
     * @return 200 with the new {@code ETag}
     */
    @Operation(summary = "Partially update a customer (PATCH)", description = "Only the fields present are changed.")
    @ApiResponse(responseCode = "200", description = "Updated")
    @ApiResponse(responseCode = "404", description = "No such customer")
    @ApiResponse(responseCode = "412", description = "If-Match does not match the current ETag")
    @PatchMapping(path = "/{id}", consumes = {MediaType.APPLICATION_JSON_VALUE, ApiHeaders.MERGE_PATCH_JSON})
    public ResponseEntity<CustomerResponse> patch(
            @Parameter(example = "1") @PathVariable Long id,
            @RequestHeader(value = HttpHeaders.IF_MATCH, required = false) String ifMatch,
            @Valid @RequestBody CustomerPatchRequest patch) {
        CustomerResponse updated = customerService.patch(id, patch, ETags.parseIfMatch(ifMatch));
        return ResponseEntity.ok().eTag(ETags.of(updated.version())).body(updated);
    }

    /**
     * Deletes a customer without payments.
     *
     * @param id      customer id
     * @param ifMatch optional ETag
     * @return 204 No Content
     */
    @Operation(summary = "Delete a customer", description = "Only customers without payments; payment methods are deleted by cascade.")
    @ApiResponse(responseCode = "204", description = "Deleted")
    @ApiResponse(responseCode = "404", description = "No such customer")
    @ApiResponse(responseCode = "409", description = "Customer has payments")
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(
            @Parameter(example = "4") @PathVariable Long id,
            @RequestHeader(value = HttpHeaders.IF_MATCH, required = false) String ifMatch) {
        customerService.delete(id, ETags.parseIfMatch(ifMatch));
        return ResponseEntity.noContent().build();
    }

    /**
     * Changes the status of many customers with one JPQL bulk UPDATE.
     *
     * @param request ids and new status
     * @return 200 with the number of customers changed
     */
    @Operation(summary = "Bulk status change", description = "One @Modifying JPQL UPDATE for all ids.")
    @ApiResponse(responseCode = "200", description = "Number of customers changed")
    @ApiResponse(responseCode = "400", description = "Validation failed")
    @PatchMapping(path = "/status", consumes = MediaType.APPLICATION_JSON_VALUE)
    public BulkOperationResult bulkStatus(@Valid @RequestBody BulkStatusRequest request) {
        return customerService.bulkUpdateStatus(request);
    }

    /**
     * Customers who never paid (JPQL {@code not exists} subquery).
     *
     * @return customers
     */
    @Operation(summary = "Customers without payments", description = "JPQL NOT EXISTS subquery.")
    @GetMapping("/without-payments")
    public List<CustomerResponse> withoutPayments() {
        return customerService.withoutPayments();
    }

    /**
     * Nested resource: the payments of one customer, with dynamic sorting.
     *
     * @param id   customer id
     * @param sort e.g. {@code ?sort=amount,desc}
     * @return payments
     */
    @Operation(summary = "Payments of a customer", description = "Dynamic Sort parameter passed to a JPQL @Query.")
    @ApiResponse(responseCode = "200", description = "Payments")
    @ApiResponse(responseCode = "404", description = "No such customer")
    @GetMapping("/{id}/payments")
    public List<PaymentResponse> payments(
            @Parameter(example = "1") @PathVariable Long id,
            @ParameterObject @SortDefault(sort = "createdAt", direction = Sort.Direction.DESC) Sort sort) {
        SortWhitelist.check(sort, PAYMENT_SORTABLE);
        return customerService.payments(id, sort);
    }
}
