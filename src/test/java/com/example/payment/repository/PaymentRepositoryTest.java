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
import com.example.payment.dto.PaymentStatusSummary;
import com.example.payment.entity.Payment;
import com.example.payment.entity.PaymentStatus;
import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;

/**
 * <b>{@code @DataJpaTest}</b>: starts only JPA (Hibernate, Spring Data repositories, Flyway) against the
 * in-memory H2 database, with each test in a transaction that is rolled back afterwards. The Flyway seed
 * data (V2) is the fixture. {@code JpaConfig} is imported so auditing fills the audit columns.
 */
@DataJpaTest
@Import(JpaConfig.class)
class PaymentRepositoryTest {

    @Autowired private PaymentRepository repository;
    @Autowired private EntityManager em;

    @Test
    void namedQueriesAndDerivedQueries() {
        Payment p = repository.findByPaymentRef("PAY-SEED-0001").orElseThrow();
        assertThat(p.getCustomer().getFullName()).isEqualTo("Aarav Sharma");   // fetched by the named query
        assertThat(repository.countByStatus(PaymentStatus.CAPTURED)).isEqualTo(3);
        assertThat(repository.findByIdempotencyKey("seed-key-0004")).map(Payment::getId).contains(4L);
        assertThat(repository.existsByCustomerId(4L)).isFalse();
        assertThat(repository.existsByMerchantId(1L)).isTrue();
        assertThat(repository.existsByPaymentMethodId(5L)).isFalse();
    }

    @Test
    void searchWithFiltersPagingAndSorting() {
        Page<Payment> page = repository.search(null, 1L, null, "INR", new BigDecimal("500"), null, null, null,
                PageRequest.of(0, 2, Sort.by(Sort.Direction.DESC, "amount")));
        assertThat(page.getTotalElements()).isEqualTo(4);   // 1500, 2500, 999, 4800 (300 is below the minimum)
        assertThat(page.getContent()).extracting(Payment::getAmount)
                .usingElementComparator(BigDecimal::compareTo)
                .containsExactly(new BigDecimal("4800"), new BigDecimal("2500"));

        Page<Payment> byTime = repository.search(PaymentStatus.CAPTURED, null, 2L, null, null, new BigDecimal("20"),
                Instant.parse("2026-11-06T00:00:00Z"), Instant.parse("2026-11-12T00:00:00Z"), PageRequest.of(0, 10));
        assertThat(byTime.getContent()).extracting(Payment::getId).containsExactlyInAnyOrder(3L);
    }

    @Test
    void dynamicSortAndFetchJoin() {
        List<Payment> asc = repository.findByCustomer(2L, Sort.by("amount"));
        assertThat(asc).extracting(Payment::getId).containsExactly(4L, 3L, 9L, 6L);
        assertThat(repository.findDetailedById(3L)).get().extracting(x -> x.getMerchant().getName()).isEqualTo("Bean There Cafe");
    }

    @Test
    void aggregatesAndSubqueries() {
        List<PaymentStatusSummary> summary = repository.summarizeByStatus();
        assertThat(summary).anySatisfy(s -> {
            assertThat(s.status()).isEqualTo(PaymentStatus.CAPTURED);
            assertThat(s.currency()).isEqualTo("GBP");
            assertThat(s.paymentCount()).isEqualTo(2);
            assertThat(s.totalAmount()).isEqualByComparingTo("42.50");
        });
        // INR average for merchant 1 = (1500+2500+999+300+4800)/5 = 2019.80; GBP average for merchant 2 = 24.0625
        assertThat(repository.findAboveMerchantAverage()).extracting(Payment::getId).containsExactly(10L, 2L, 6L, 9L);
    }

    @Test
    void nativeDailyVolume() {
        List<DailyVolumeView> rows = repository.dailyVolumeByMerchant(2L);
        assertThat(rows).hasSize(4);   // payments on 6, 7, 9 and 11 November
        assertThat(rows.get(0).getDay()).hasToString("2026-11-06");
        assertThat(rows.get(0).getPaymentCount()).isEqualTo(1L);
        assertThat(rows.get(0).getTotalAmount()).isEqualByComparingTo("12.50");
    }

    @Test
    void bulkSettlementExpiryAndPurge() {
        Instant now = Instant.parse("2026-12-01T00:00:00Z");
        List<Long> ready = repository.findIdsReadyForSettlement(now);
        assertThat(ready).containsExactly(2L, 3L, 9L);
        assertThat(repository.markSettled(ready, now, "test")).isEqualTo(3);
        assertThat(repository.markSettled(ready, now, "test")).isZero();   // idempotent
        Payment settled = repository.findById(2L).orElseThrow();
        assertThat(settled.getStatus()).isEqualTo(PaymentStatus.SETTLED);
        assertThat(settled.getVersion()).isEqualTo(1L);
        assertThat(settled.getLastModifiedBy()).isEqualTo("test");

        assertThat(repository.expireStaleInitiated(now, now, "test")).isEqualTo(1);   // payment 5
        em.clear();
        assertThat(repository.findById(5L)).get().extracting(Payment::getStatus).isEqualTo(PaymentStatus.FAILED);

        // 6 (FAILED) and 7 (CANCELLED) have no ledger rows; 5 was updated "now" so it is too recent
        assertThat(repository.purgeClosedPayments(Instant.parse("2026-11-30T00:00:00Z"))).isEqualTo(2);
        assertThat(repository.findAllById(List.of(6L, 7L))).isEmpty();
    }

    @Test
    void pessimisticLockQueryReturnsRow() {
        assertThat(repository.findByIdForUpdate(4L)).isPresent();
    }
}
