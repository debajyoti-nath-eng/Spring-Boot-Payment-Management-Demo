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

import com.example.payment.dto.CustomerSpendReport;
import com.example.payment.dto.MerchantRevenueReport;
import com.example.payment.dto.PaymentResponse;
import com.example.payment.dto.PaymentStatusSummary;
import com.example.payment.dto.RefundSummaryReport;
import com.example.payment.exception.InvalidRequestException;
import com.example.payment.repository.LedgerBalanceView;
import com.example.payment.service.PaymentService;
import com.example.payment.service.ReportService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Reporting endpoints, each backed by one aggregate JPQL query. See the repository JavaDoc for the query
 * technique behind every report.
 */
@RestController
@RequestMapping(path = "/api/v1/reports", produces = MediaType.APPLICATION_JSON_VALUE)
@Tag(name = "Reports")
public class ReportController {

    private final ReportService reportService;
    private final PaymentService paymentService;

    /**
     * Constructor injection.
     *
     * @param reportService  report queries
     * @param paymentService payment queries
     */
    public ReportController(ReportService reportService, PaymentService paymentService) {
        this.reportService = reportService;
        this.paymentService = paymentService;
    }

    /**
     * Payment count and amount per status and currency.
     *
     * @return report rows
     */
    @Operation(summary = "Payments by status", description = "GROUP BY status, currency with select new DTO.")
    @GetMapping("/payment-status")
    public List<PaymentStatusSummary> paymentStatus() {
        return reportService.statusSummary();
    }

    /**
     * Revenue per merchant in a time range.
     *
     * @param from        inclusive start (ISO-8601)
     * @param to          exclusive end (ISO-8601)
     * @param minPayments only merchants with at least this many payments
     * @return report rows
     */
    @Operation(summary = "Merchant revenue", description = "JOIN, GROUP BY, HAVING count(p) >= :minPayments, select new DTO.")
    @ApiResponse(responseCode = "200", description = "Report rows")
    @ApiResponse(responseCode = "400", description = "Invalid range")
    @GetMapping("/merchant-revenue")
    public List<MerchantRevenueReport> merchantRevenue(
            @Parameter(example = "2026-10-01T00:00:00Z")
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
            @Parameter(example = "2027-01-01T00:00:00Z")
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to,
            @Parameter(example = "1") @RequestParam(defaultValue = "1") @Min(1) long minPayments) {
        if (!from.isBefore(to)) {
            throw new InvalidRequestException("from must be before to");
        }
        return reportService.merchantRevenue(from, to, minPayments);
    }

    /**
     * Customers whose captured spend reaches a threshold.
     *
     * @param minTotal threshold
     * @return report rows
     */
    @Operation(summary = "Top spenders", description = "GROUP BY with HAVING sum(...) >= :minTotal and ORDER BY an aggregate.")
    @GetMapping("/top-spenders")
    public List<CustomerSpendReport> topSpenders(
            @Parameter(example = "100") @RequestParam(defaultValue = "0") @DecimalMin("0") BigDecimal minTotal) {
        return reportService.topSpenders(minTotal);
    }

    /**
     * Completed refunds per merchant.
     *
     * @param minRefunds only merchants with at least this many refunds
     * @return report rows
     */
    @Operation(summary = "Refunds by merchant", description = "Join across Refund -> Payment -> Merchant with GROUP BY / HAVING.")
    @GetMapping("/refunds-by-merchant")
    public List<RefundSummaryReport> refundsByMerchant(
            @Parameter(example = "1") @RequestParam(defaultValue = "1") @Min(1) long minRefunds) {
        return reportService.refundsByMerchant(minRefunds);
    }

    /**
     * Ledger balance per merchant and currency.
     *
     * @return report rows
     */
    @Operation(summary = "Merchant ledger balances", description = "SUM(CASE WHEN ...) conditional aggregation into an interface projection.")
    @GetMapping("/merchant-balances")
    public List<LedgerBalanceView> merchantBalances() {
        return reportService.merchantBalances();
    }

    /**
     * Payments above their merchant's average.
     *
     * @return payments
     */
    @Operation(summary = "Payments above their merchant's average", description = "Correlated scalar subquery with AVG.")
    @GetMapping("/payments-above-merchant-average")
    public List<PaymentResponse> aboveMerchantAverage() {
        return paymentService.aboveMerchantAverage();
    }
}
