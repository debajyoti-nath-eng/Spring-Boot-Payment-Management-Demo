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
package com.example.payment.service;

import com.example.payment.dto.CustomerSpendReport;
import com.example.payment.dto.MerchantRevenueReport;
import com.example.payment.dto.PaymentStatusSummary;
import com.example.payment.dto.RefundSummaryReport;
import com.example.payment.entity.PaymentStatus;
import com.example.payment.repository.CustomerRepository;
import com.example.payment.repository.LedgerBalanceView;
import com.example.payment.repository.LedgerTransactionRepository;
import com.example.payment.repository.MerchantRepository;
import com.example.payment.repository.PaymentRepository;
import com.example.payment.repository.RefundRepository;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.EnumSet;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Read-only reports built from aggregate JPQL queries.
 *
 * <p><b>{@code propagation = SUPPORTS}</b>: a report joins the caller's transaction if there is one and
 * otherwise runs without starting a new one. Combined with {@code readOnly = true} this is a common choice
 * for pure queries.</p>
 */
@Service
@Transactional(readOnly = true, propagation = Propagation.SUPPORTS)
public class ReportService {

    private final PaymentRepository paymentRepository;
    private final MerchantRepository merchantRepository;
    private final CustomerRepository customerRepository;
    private final RefundRepository refundRepository;
    private final LedgerTransactionRepository ledgerRepository;

    /**
     * Constructor injection.
     *
     * @param paymentRepository  payment repository
     * @param merchantRepository merchant repository
     * @param customerRepository customer repository
     * @param refundRepository   refund repository
     * @param ledgerRepository   ledger repository
     */
    public ReportService(PaymentRepository paymentRepository, MerchantRepository merchantRepository,
                         CustomerRepository customerRepository, RefundRepository refundRepository,
                         LedgerTransactionRepository ledgerRepository) {
        this.paymentRepository = paymentRepository;
        this.merchantRepository = merchantRepository;
        this.customerRepository = customerRepository;
        this.refundRepository = refundRepository;
        this.ledgerRepository = ledgerRepository;
    }

    /**
     * Payment count and amount per status and currency.
     *
     * @return report rows
     */
    public List<PaymentStatusSummary> statusSummary() {
        return paymentRepository.summarizeByStatus();
    }

    /**
     * Revenue per merchant in a time range.
     *
     * @param from        inclusive start
     * @param to          exclusive end
     * @param minPayments minimum payments per row
     * @return report rows
     */
    public List<MerchantRevenueReport> merchantRevenue(Instant from, Instant to, long minPayments) {
        return merchantRepository.revenueReport(from, to, minPayments);
    }

    /**
     * Customers whose captured spend is at least {@code minTotal}.
     *
     * @param minTotal threshold
     * @return report rows
     */
    public List<CustomerSpendReport> topSpenders(BigDecimal minTotal) {
        return customerRepository.findTopSpenders(EnumSet.of(PaymentStatus.CAPTURED, PaymentStatus.SETTLED), minTotal);
    }

    /**
     * Completed refunds per merchant.
     *
     * @param minRefunds minimum refunds per row
     * @return report rows
     */
    public List<RefundSummaryReport> refundsByMerchant(long minRefunds) {
        return refundRepository.summarizeByMerchant(minRefunds);
    }

    /**
     * Ledger balances per merchant.
     *
     * @return report rows
     */
    public List<LedgerBalanceView> merchantBalances() {
        return ledgerRepository.merchantBalances();
    }
}
