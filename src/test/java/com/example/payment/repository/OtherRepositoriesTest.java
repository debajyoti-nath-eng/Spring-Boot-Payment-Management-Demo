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
package com.example.payment.repository;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.payment.config.JpaConfig;
import com.example.payment.dto.CustomerSpendReport;
import com.example.payment.dto.MerchantRevenueReport;
import com.example.payment.dto.RefundSummaryReport;
import com.example.payment.entity.Customer;
import com.example.payment.entity.CustomerStatus;
import com.example.payment.entity.LedgerTransaction;
import com.example.payment.entity.Merchant;
import com.example.payment.entity.MerchantStatus;
import com.example.payment.entity.PaymentMethod;
import com.example.payment.entity.PaymentStatus;
import com.example.payment.entity.TransactionType;
import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.EnumSet;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * {@code @DataJpaTest} for the customer, merchant, payment-method, refund and ledger repositories.
 */
@DataJpaTest
@Import(JpaConfig.class)
class OtherRepositoriesTest {

    @Autowired private CustomerRepository customers;
    @Autowired private MerchantRepository merchants;
    @Autowired private PaymentMethodRepository methods;
    @Autowired private RefundRepository refunds;
    @Autowired private LedgerTransactionRepository ledger;
    @Autowired private EntityManager em;
    @Autowired private PlatformTransactionManager transactionManager;

    @Test
    void customerSearchFetchJoinAndSubquery() {
        Page<Customer> page = customers.search(CustomerStatus.ACTIVE, "IN", "SHARMA", PageRequest.of(0, 10));
        assertThat(page.getContent()).extracting(Customer::getId).containsExactly(1L);
        assertThat(customers.search(null, null, null, PageRequest.of(0, 2, Sort.by("fullName"))).getTotalElements())
                .isEqualTo(4);

        Customer withMethods = customers.findWithPaymentMethodsById(1L).orElseThrow();
        em.detach(withMethods);
        assertThat(withMethods.getPaymentMethods()).hasSize(2);   // initialised: no LazyInitializationException

        assertThat(customers.findCustomersWithoutPayments()).extracting(Customer::getId).containsExactly(4L);
        assertThat(customers.existsByEmailIgnoreCase("AARAV.SHARMA@example.com")).isTrue();
        assertThat(customers.existsByEmailIgnoreCaseAndIdNot("aarav.sharma@example.com", 1L)).isFalse();
        assertThat(customers.findByEmailIgnoreCase("priya.patel@example.com")).isPresent();
    }

    @Test
    void customerReportsBulkUpdateAndAuditing() {
        List<CustomerSpendReport> spenders = customers.findTopSpenders(
                EnumSet.of(PaymentStatus.CAPTURED, PaymentStatus.SETTLED), new BigDecimal("100"));
        assertThat(spenders).extracting(CustomerSpendReport::customerId).containsExactly(1L, 3L);
        assertThat(spenders.get(0).totalCaptured()).isEqualByComparingTo("4000.00");

        assertThat(customers.bulkUpdateStatus(List.of(1L, 2L, 3L), CustomerStatus.SUSPENDED, Instant.now(), "test"))
                .isEqualTo(2);   // 3 is already SUSPENDED
        assertThat(customers.findById(1L)).get().extracting(Customer::getStatus).isEqualTo(CustomerStatus.SUSPENDED);

        Customer created = customers.saveAndFlush(new Customer("New", "new@example.com", null, "GB"));
        assertThat(created.getId()).isGreaterThanOrEqualTo(1001L);
        assertThat(created.getCreatedAt()).isNotNull();
        assertThat(created.getCreatedBy()).isEqualTo(JpaConfig.DEFAULT_AUDITOR);
        assertThat(created.getVersion()).isZero();
    }

    /**
     * OPTIMISTIC_FORCE_INCREMENT bumps the version when the transaction <b>commits</b>, so this test opts out
     * of the rolled-back test transaction and commits a real one with a {@link TransactionTemplate}.
     */
    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void forceIncrementBumpsVersionOnCommit() {
        TransactionTemplate tx = new TransactionTemplate(transactionManager);
        Long before = tx.execute(s -> customers.findById(2L).orElseThrow().getVersion());
        tx.executeWithoutResult(s -> customers.findByIdForceIncrement(2L).orElseThrow());   // no field changed
        Long after = tx.execute(s -> customers.findById(2L).orElseThrow().getVersion());
        assertThat(after).isEqualTo(before + 1);
    }

    @Test
    void merchantNamedQueryProjectionAndRevenue() {
        assertThat(merchants.findActiveByCountry("GB")).extracting(Merchant::getMerchantCode).containsExactly("MER-CAFE002");
        assertThat(merchants.findActiveByCountry("US")).isEmpty();   // Skyline Travel is SUSPENDED
        assertThat(merchants.findByMerchantCode("MER-BOOKS01")).isPresent();
        assertThat(merchants.existsByMerchantCode("MER-NONE")).isFalse();

        Page<MerchantSummaryView> page = merchants.findSummaries(MerchantStatus.ACTIVE, PageRequest.of(0, 10, Sort.by("name")));
        assertThat(page.getContent()).extracting(MerchantSummaryView::getName).containsExactly("Bean There Cafe", "Paper Trail Books");

        List<MerchantRevenueReport> revenue = merchants.revenueReport(Instant.parse("2026-11-01T00:00:00Z"),
                Instant.parse("2026-12-01T00:00:00Z"), 2);
        assertThat(revenue).extracting(MerchantRevenueReport::merchantCode).containsExactly("MER-BOOKS01", "MER-CAFE002");
        assertThat(revenue.get(0).netRevenue()).isEqualByComparingTo("3500.00");
    }

    @Test
    void paymentMethodBulkOperations() {
        assertThat(methods.findByCustomerIdOrderByIdAsc(1L)).extracting(PaymentMethod::getId).containsExactly(1L, 2L);
        assertThat(methods.findByIdAndCustomerId(1L, 2L)).isEmpty();   // belongs to customer 1, not 2
        assertThat(methods.existsByToken("tok_demoA1b2C3d4E5f6G7h8")).isTrue();

        assertThat(methods.clearOtherDefaults(1L, 2L)).isEqualTo(1);
        em.clear();
        assertThat(methods.findById(1L)).get().extracting(PaymentMethod::isDefaultMethod).isEqualTo(false);

        // customer 3's expired card is still used by payment 8, so it is kept
        assertThat(methods.deleteExpiredUnused(3L, 2026, 12)).isZero();
        Customer c = customers.findById(4L).orElseThrow();
        PaymentMethod old = new PaymentMethod(com.example.payment.entity.PaymentMethodType.CARD, "tok_oldcard000000001",
                com.example.payment.entity.CardBrand.RUPAY, "1234", 3, 2024, null);
        c.addPaymentMethod(old);
        methods.saveAndFlush(old);
        assertThat(methods.deleteExpiredUnused(4L, 2026, 12)).isEqualTo(1);
    }

    @Test
    void refundAndLedgerQueries() {
        assertThat(refunds.sumCompletedByPayment(1L)).isEqualByComparingTo("500.00");
        assertThat(refunds.sumCompletedByPayment(2L)).isEqualByComparingTo("0");   // only a FAILED refund
        assertThat(refunds.findByPaymentIdOrderByIdAsc(1L)).hasSize(1);
        assertThat(refunds.findByIdAndPaymentId(1L, 2L)).isEmpty();
        assertThat(refunds.findByIdempotencyKey("seed-refund-key-0002")).isPresent();
        assertThat(refunds.summarizeByMerchant(1)).extracting(RefundSummaryReport::merchantId).containsExactly(1L, 2L);

        assertThat(ledger.findByPaymentIdOrderByIdAsc(1L)).extracting(LedgerTransaction::getType)
                .containsExactly(TransactionType.AUTHORIZATION, TransactionType.CAPTURE, TransactionType.SETTLEMENT,
                        TransactionType.REFUND);
        assertThat(ledger.search(TransactionType.CAPTURE, "GBP", PageRequest.of(0, 10)).getTotalElements()).isEqualTo(2);
        assertThat(ledger.findLatest(3)).extracting(LedgerTransaction::getId).containsExactly(16L, 15L, 14L);
        assertThat(ledger.merchantBalances()).anySatisfy(b -> {
            assertThat(b.getMerchantId()).isEqualTo(2L);
            assertThat(b.getCapturedTotal()).isEqualByComparingTo("32.50");
            assertThat(b.getRefundedTotal()).isEqualByComparingTo("12.50");
            assertThat(b.getNetBalance()).isEqualByComparingTo("20.00");
        });
    }
}
