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

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.payment.dto.BulkStatusRequest;
import com.example.payment.dto.CustomerPatchRequest;
import com.example.payment.dto.CustomerRequest;
import com.example.payment.dto.MerchantRequest;
import com.example.payment.dto.PaymentMethodRequest;
import com.example.payment.entity.CardBrand;
import com.example.payment.entity.Customer;
import com.example.payment.entity.CustomerStatus;
import com.example.payment.entity.Merchant;
import com.example.payment.entity.MerchantStatus;
import com.example.payment.entity.PaymentMethod;
import com.example.payment.entity.PaymentMethodType;
import com.example.payment.exception.ConflictException;
import com.example.payment.exception.ResourceNotFoundException;
import com.example.payment.repository.CustomerRepository;
import com.example.payment.repository.MerchantRepository;
import com.example.payment.repository.PaymentMethodRepository;
import com.example.payment.repository.PaymentRepository;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;

/**
 * Mockito unit tests of {@link CustomerService}, {@link MerchantService} and {@link PaymentMethodService}.
 */
@ExtendWith(MockitoExtension.class)
class CustomerMerchantServiceTest {

    @Mock private CustomerRepository customerRepository;
    @Mock private MerchantRepository merchantRepository;
    @Mock private PaymentMethodRepository paymentMethodRepository;
    @Mock private PaymentRepository paymentRepository;

    private CustomerService customers;
    private MerchantService merchants;
    private PaymentMethodService methods;

    @BeforeEach
    void setUp() {
        Clock clock = Clock.fixed(Instant.parse("2026-12-01T00:00:00Z"), ZoneOffset.UTC);
        customers = new CustomerService(customerRepository, paymentRepository, clock);
        merchants = new MerchantService(merchantRepository, paymentRepository);
        methods = new PaymentMethodService(customerRepository, paymentMethodRepository, paymentRepository, clock);
    }

    @Test
    void customerSearchNormalisesFilters() {
        when(customerRepository.search(CustomerStatus.ACTIVE, "IN", null, PageRequest.of(0, 5)))
                .thenReturn(new PageImpl<>(List.of(TestData.customer(1))));
        assertThat(customers.search(CustomerStatus.ACTIVE, "in", "  ", PageRequest.of(0, 5)).content()).hasSize(1);
    }

    @Test
    void customerCreateReplacePatchDelete() {
        CustomerRequest req = new CustomerRequest("A", "a@example.com", null, "IN");
        when(customerRepository.existsByEmailIgnoreCase("a@example.com")).thenReturn(true);
        assertThatThrownBy(() -> customers.create(req)).isInstanceOf(ConflictException.class);
        when(customerRepository.existsByEmailIgnoreCase("a@example.com")).thenReturn(false);
        when(customerRepository.save(any(Customer.class))).thenAnswer(inv -> TestData.withId(inv.getArgument(0), 7L));
        assertThat(customers.create(req).id()).isEqualTo(7L);

        Customer c = TestData.customer(7);
        when(customerRepository.findById(7L)).thenReturn(Optional.of(c));
        assertThat(customers.replace(7L, new CustomerRequest("B", "b@example.com", "+911234567", "GB"), null).countryCode())
                .isEqualTo("GB");
        when(customerRepository.existsByEmailIgnoreCaseAndIdNot("taken@example.com", 7L)).thenReturn(true);
        assertThatThrownBy(() -> customers.patch(7L, new CustomerPatchRequest(null, "taken@example.com", null, null), null))
                .isInstanceOf(ConflictException.class);
        assertThat(customers.patch(7L, new CustomerPatchRequest("Renamed", null, null, null), null).fullName())
                .isEqualTo("Renamed");

        when(paymentRepository.existsByCustomerId(7L)).thenReturn(true);
        assertThatThrownBy(() -> customers.delete(7L, null)).isInstanceOf(ConflictException.class);
        when(paymentRepository.existsByCustomerId(7L)).thenReturn(false);
        customers.delete(7L, null);
        verify(customerRepository).delete(c);

        when(customerRepository.findById(8L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> customers.get(8L, false)).isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void customerQueries() {
        Customer c = TestData.customer(1);
        TestData.card(1, c, 2099);
        when(customerRepository.findWithPaymentMethodsById(1L)).thenReturn(Optional.of(c));
        assertThat(customers.get(1L, true).paymentMethods()).hasSize(1);
        when(customerRepository.existsByEmailIgnoreCase("x@example.com")).thenReturn(true);
        assertThat(customers.existsByEmail("x@example.com")).isTrue();
        when(customerRepository.bulkUpdateStatus(any(), eq(CustomerStatus.CLOSED), any(), anyString())).thenReturn(2);
        assertThat(customers.bulkUpdateStatus(new BulkStatusRequest(List.of(1L, 2L), CustomerStatus.CLOSED)).affected())
                .isEqualTo(2);
        when(customerRepository.findCustomersWithoutPayments()).thenReturn(List.of(c));
        assertThat(customers.withoutPayments()).hasSize(1);
        when(customerRepository.existsById(9L)).thenReturn(false);
        assertThatThrownBy(() -> customers.payments(9L, Sort.unsorted())).isInstanceOf(ResourceNotFoundException.class);
        when(customerRepository.existsById(1L)).thenReturn(true);
        when(paymentRepository.findByCustomer(1L, Sort.by("amount"))).thenReturn(List.of(TestData.payment(3, "5")));
        assertThat(customers.payments(1L, Sort.by("amount"))).hasSize(1);
    }

    @Test
    void merchantLifecycle() {
        MerchantRequest create = new MerchantRequest("MER-NEW0001", "New", "5411", "IN", "INR", new BigDecimal("0.01"), null);
        when(merchantRepository.existsByMerchantCode("MER-NEW0001")).thenReturn(true);
        assertThatThrownBy(() -> merchants.create(create)).isInstanceOf(ConflictException.class);
        when(merchantRepository.existsByMerchantCode("MER-NEW0001")).thenReturn(false);
        when(merchantRepository.save(any(Merchant.class))).thenAnswer(inv -> TestData.withId(inv.getArgument(0), 5L));
        assertThat(merchants.create(create).merchantCode()).isEqualTo("MER-NEW0001");

        Merchant m = TestData.merchant(5);
        when(merchantRepository.findById(5L)).thenReturn(Optional.of(m));
        assertThat(merchants.replace(5L, new MerchantRequest(null, "Renamed", "5411", "GB", "GBP", BigDecimal.ZERO,
                MerchantStatus.SUSPENDED), null).status()).isEqualTo(MerchantStatus.SUSPENDED);
        assertThat(merchants.get(5L).name()).isEqualTo("Renamed");
        when(paymentRepository.dailyVolumeByMerchant(5L)).thenReturn(List.of());
        assertThat(merchants.dailyVolume(5L)).isEmpty();

        when(paymentRepository.existsByMerchantId(5L)).thenReturn(true);
        assertThatThrownBy(() -> merchants.delete(5L, null)).isInstanceOf(ConflictException.class);
        when(paymentRepository.existsByMerchantId(5L)).thenReturn(false);
        merchants.delete(5L, null);
        verify(merchantRepository).delete(m);

        when(merchantRepository.findByMerchantCode("MER-NONE")).thenReturn(Optional.empty());
        assertThatThrownBy(() -> merchants.getByCode("mer-none")).isInstanceOf(ResourceNotFoundException.class);
        when(merchantRepository.findActiveByCountry("IN")).thenReturn(List.of(m));
        assertThat(merchants.activeByCountry("in")).hasSize(1);
    }

    @Test
    void paymentMethodAddDefaultDisableDelete() {
        Customer c = TestData.customer(1);
        PaymentMethodRequest req = new PaymentMethodRequest(PaymentMethodType.CARD, "tok_abcdefghijkl1", CardBrand.VISA,
                "4242", 12, 2030, null, null);
        when(customerRepository.findByIdForceIncrement(1L)).thenReturn(Optional.of(c));
        when(paymentMethodRepository.existsByToken("tok_abcdefghijkl1")).thenReturn(true);
        assertThatThrownBy(() -> methods.add(1L, req)).isInstanceOf(ConflictException.class);

        when(paymentMethodRepository.existsByToken("tok_abcdefghijkl1")).thenReturn(false);
        when(paymentMethodRepository.findByCustomerIdOrderByIdAsc(1L)).thenReturn(List.of());
        when(paymentMethodRepository.saveAndFlush(any(PaymentMethod.class)))
                .thenAnswer(inv -> TestData.withId(inv.getArgument(0), 11L));
        assertThat(methods.add(1L, req).defaultMethod()).isTrue();   // first method becomes the default
        verify(paymentMethodRepository).clearOtherDefaults(1L, 11L);

        PaymentMethod pm = TestData.card(12, c, 2030);
        when(paymentMethodRepository.findByIdAndCustomerId(12L, 1L)).thenReturn(Optional.of(pm));
        assertThat(methods.get(1L, 12L).id()).isEqualTo(12L);
        assertThat(methods.makeDefault(1L, 12L).defaultMethod()).isTrue();
        assertThat(methods.setEnabled(1L, 12L, false).enabled()).isFalse();
        assertThatThrownBy(() -> methods.makeDefault(1L, 12L)).isInstanceOf(ConflictException.class);

        when(paymentRepository.existsByPaymentMethodId(12L)).thenReturn(true);
        assertThatThrownBy(() -> methods.delete(1L, 12L)).isInstanceOf(ConflictException.class);
        when(paymentRepository.existsByPaymentMethodId(12L)).thenReturn(false);
        methods.delete(1L, 12L);
        assertThat(c.getPaymentMethods()).doesNotContain(pm);

        when(customerRepository.existsById(1L)).thenReturn(true);
        when(paymentMethodRepository.deleteExpiredUnused(1L, 2026, 12)).thenReturn(3);
        assertThat(methods.deleteExpired(1L).affected()).isEqualTo(3);
        assertThat(methods.list(1L)).isEmpty();

        when(customerRepository.existsById(2L)).thenReturn(false);
        assertThatThrownBy(() -> methods.list(2L)).isInstanceOf(ResourceNotFoundException.class);
        verify(paymentMethodRepository, never()).deleteExpiredUnused(eq(2L), anyInt(), anyInt());
    }
}
