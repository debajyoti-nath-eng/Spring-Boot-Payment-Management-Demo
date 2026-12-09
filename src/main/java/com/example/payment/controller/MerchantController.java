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

import com.example.payment.dto.MerchantRequest;
import com.example.payment.dto.MerchantResponse;
import com.example.payment.dto.PageResponse;
import com.example.payment.entity.MerchantStatus;
import com.example.payment.repository.DailyVolumeView;
import com.example.payment.repository.MerchantSummaryView;
import com.example.payment.service.MerchantService;
import com.example.payment.validation.ValidationGroups.Create;
import com.example.payment.validation.ValidationGroups.Update;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.net.URI;
import java.util.List;
import java.util.Set;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

/**
 * REST endpoints for merchants.
 *
 * <p><b>Validation groups:</b> {@code @Validated(Create.class)} on POST and {@code @Validated(Update.class)}
 * on PUT select different rules of the same {@link MerchantRequest}. (Unlike {@code @Valid},
 * Spring's {@code @Validated} accepts groups.) The methods with a group deliberately have no other constraint
 * annotations: if they had, Spring would run method validation with the Default group instead.</p>
 */
@RestController
@RequestMapping(path = "/api/v1/merchants", produces = MediaType.APPLICATION_JSON_VALUE)
@Tag(name = "Merchants")
public class MerchantController {

    private static final Set<String> SORTABLE = Set.of("id", "merchantCode", "name", "countryCode", "status");

    private final MerchantService merchantService;

    /**
     * Constructor injection.
     *
     * @param merchantService business logic
     */
    public MerchantController(MerchantService merchantService) {
        this.merchantService = merchantService;
    }

    /**
     * Pages of merchant summaries (interface projection).
     *
     * @param status   optional status filter
     * @param pageable page, size and sort
     * @return one page
     */
    @Operation(summary = "List merchant summaries", description = "Interface-based projection: only five columns are selected.")
    @ApiResponse(responseCode = "200", description = "One page")
    @GetMapping
    public ResponseEntity<PageResponse<MerchantSummaryView>> list(
            @Parameter(example = "ACTIVE") @RequestParam(required = false) MerchantStatus status,
            @ParameterObject @PageableDefault(sort = "name") Pageable pageable) {
        SortWhitelist.check(pageable.getSort(), SORTABLE);
        PageResponse<MerchantSummaryView> page = merchantService.summaries(status, pageable);
        return ResponseEntity.ok().header(ApiHeaders.TOTAL_COUNT, String.valueOf(page.totalElements())).body(page);
    }

    /**
     * Reads one merchant.
     *
     * @param id merchant id
     * @return 200 with {@code ETag}
     */
    @Operation(summary = "Get a merchant")
    @ApiResponse(responseCode = "200", description = "Found")
    @ApiResponse(responseCode = "404", description = "No such merchant")
    @GetMapping("/{id}")
    public ResponseEntity<MerchantResponse> get(@Parameter(example = "1") @PathVariable Long id) {
        MerchantResponse m = merchantService.get(id);
        return ResponseEntity.ok().eTag(ETags.of(m.version())).body(m);
    }

    /**
     * Reads one merchant by its business key (derived query).
     *
     * @param merchantCode merchant code
     * @return the merchant
     */
    @Operation(summary = "Get a merchant by code", description = "Derived query findByMerchantCode.")
    @ApiResponse(responseCode = "200", description = "Found")
    @ApiResponse(responseCode = "404", description = "No such merchant")
    @GetMapping("/code/{merchantCode}")
    public MerchantResponse getByCode(@Parameter(example = "MER-BOOKS01") @PathVariable String merchantCode) {
        return merchantService.getByCode(merchantCode);
    }

    /**
     * Active merchants of a country ({@code @NamedQuery}).
     *
     * @param country ISO-3166 alpha-2 country code
     * @return merchants by name
     */
    @Operation(summary = "Active merchants in a country", description = "Runs the JPA @NamedQuery Merchant.findActiveByCountry.")
    @GetMapping("/active")
    public List<MerchantResponse> active(@Parameter(example = "IN") @RequestParam String country) {
        return merchantService.activeByCountry(country);
    }

    /**
     * Creates a merchant (validation group {@link Create}).
     *
     * @param request body
     * @return 201 with {@code Location}
     */
    @Operation(summary = "Create a merchant", description = "Validation group Create: merchantCode required, status must be omitted.")
    @ApiResponse(responseCode = "201", description = "Created")
    @ApiResponse(responseCode = "400", description = "Validation failed")
    @ApiResponse(responseCode = "409", description = "Merchant code already exists")
    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<MerchantResponse> create(@Validated(Create.class) @RequestBody MerchantRequest request) {
        MerchantResponse created = merchantService.create(request);
        URI location = ServletUriComponentsBuilder.fromCurrentRequest().path("/{id}").buildAndExpand(created.id()).toUri();
        return ResponseEntity.created(location).eTag(ETags.of(created.version())).body(created);
    }

    /**
     * Replaces a merchant (validation group {@link Update}).
     *
     * @param id      merchant id
     * @param ifMatch optional ETag
     * @param request body
     * @return 200 with the new {@code ETag}
     */
    @Operation(summary = "Replace a merchant (PUT)", description = "Validation group Update: merchantCode must be omitted, status required.")
    @ApiResponse(responseCode = "200", description = "Updated")
    @ApiResponse(responseCode = "400", description = "Validation failed")
    @ApiResponse(responseCode = "404", description = "No such merchant")
    @ApiResponse(responseCode = "412", description = "If-Match does not match")
    @PutMapping(path = "/{id}", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<MerchantResponse> replace(
            @Parameter(example = "1") @PathVariable Long id,
            @RequestHeader(value = HttpHeaders.IF_MATCH, required = false) String ifMatch,
            @Validated(Update.class) @RequestBody MerchantRequest request) {
        MerchantResponse updated = merchantService.replace(id, request, ETags.parseIfMatch(ifMatch));
        return ResponseEntity.ok().eTag(ETags.of(updated.version())).body(updated);
    }

    /**
     * Deletes a merchant without payments.
     *
     * @param id      merchant id
     * @param ifMatch optional ETag
     * @return 204
     */
    @Operation(summary = "Delete a merchant without payments")
    @ApiResponse(responseCode = "204", description = "Deleted")
    @ApiResponse(responseCode = "404", description = "No such merchant")
    @ApiResponse(responseCode = "409", description = "Merchant has payments")
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@Parameter(example = "3") @PathVariable Long id,
                                       @RequestHeader(value = HttpHeaders.IF_MATCH, required = false) String ifMatch) {
        merchantService.delete(id, ETags.parseIfMatch(ifMatch));
        return ResponseEntity.noContent().build();
    }

    /**
     * Daily payment volume of a merchant (native SQL query).
     *
     * @param id merchant id
     * @return rows per day and currency
     */
    @Operation(summary = "Daily volume of a merchant", description = "Native SQL query mapped to an interface projection.")
    @ApiResponse(responseCode = "200", description = "Rows per day and currency")
    @ApiResponse(responseCode = "404", description = "No such merchant")
    @GetMapping("/{id}/daily-volume")
    public List<DailyVolumeView> dailyVolume(@Parameter(example = "1") @PathVariable Long id) {
        return merchantService.dailyVolume(id);
    }
}
