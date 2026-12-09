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

import com.example.payment.dto.LedgerTransactionResponse;
import com.example.payment.dto.PageResponse;
import com.example.payment.entity.TransactionType;
import com.example.payment.service.LedgerService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Read-only access to the append-only ledger. There are deliberately no POST/PUT/PATCH/DELETE endpoints:
 * ledger rows are written only by the payment services. Other methods are answered with 405.
 */
@RestController
@RequestMapping(path = "/api/v1/transactions", produces = MediaType.APPLICATION_JSON_VALUE)
@Tag(name = "Ledger")
public class LedgerController {

    private static final Set<String> SORTABLE = Set.of("id", "type", "amount", "currency", "createdAt");

    private final LedgerService ledgerService;

    /**
     * Constructor injection.
     *
     * @param ledgerService ledger queries
     */
    public LedgerController(LedgerService ledgerService) {
        this.ledgerService = ledgerService;
    }

    /**
     * Pages of ledger entries.
     *
     * @param type     optional type filter
     * @param currency optional currency filter
     * @param pageable page, size and sort
     * @return one page
     */
    @Operation(summary = "Search ledger transactions", description = "JPQL @Query with paging; Spring derives the count query.")
    @ApiResponse(responseCode = "200", description = "One page")
    @GetMapping
    public PageResponse<LedgerTransactionResponse> search(
            @Parameter(example = "CAPTURE") @RequestParam(required = false) TransactionType type,
            @Parameter(example = "INR") @RequestParam(required = false) String currency,
            @ParameterObject @PageableDefault(sort = "id", direction = Sort.Direction.DESC) Pageable pageable) {
        SortWhitelist.check(pageable.getSort(), SORTABLE);
        return ledgerService.search(type, currency == null ? null : currency.toUpperCase(Locale.ROOT), pageable);
    }

    /**
     * The newest entries (native query with LIMIT).
     *
     * @param limit how many (1-100)
     * @return newest first
     */
    @Operation(summary = "Latest ledger transactions", description = "Native SQL with a bound LIMIT parameter.")
    @ApiResponse(responseCode = "200", description = "Newest first")
    @ApiResponse(responseCode = "400", description = "limit out of range")
    @GetMapping("/latest")
    public List<LedgerTransactionResponse> latest(
            @Parameter(example = "5") @RequestParam(defaultValue = "10") @Min(1) @Max(100) int limit) {
        return ledgerService.latest(limit);
    }

    /**
     * One ledger entry.
     *
     * @param id entry id
     * @return the entry
     */
    @Operation(summary = "Get one ledger transaction")
    @ApiResponse(responseCode = "200", description = "Found")
    @ApiResponse(responseCode = "404", description = "No such entry")
    @GetMapping("/{id}")
    public LedgerTransactionResponse get(@Parameter(example = "1") @PathVariable Long id) {
        return ledgerService.get(id);
    }
}
