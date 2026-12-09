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

import com.example.payment.dto.BulkOperationResult;
import com.example.payment.dto.PaymentMethodRequest;
import com.example.payment.dto.PaymentMethodResponse;
import com.example.payment.entity.Customer;
import com.example.payment.entity.PaymentMethod;
import com.example.payment.exception.ConflictException;
import com.example.payment.exception.ResourceNotFoundException;
import com.example.payment.repository.CustomerRepository;
import com.example.payment.repository.PaymentMethodRepository;
import com.example.payment.repository.PaymentRepository;
import java.time.Clock;
import java.time.YearMonth;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Business logic for a customer's tokenised payment methods (a nested resource).
 *
 * <p>Adding or removing a method loads the customer with {@code OPTIMISTIC_FORCE_INCREMENT}, so the
 * customer's version (ETag) changes too.</p>
 */
@Service
@Transactional(readOnly = true)
public class PaymentMethodService {

    private static final Logger log = LoggerFactory.getLogger(PaymentMethodService.class);

    private final CustomerRepository customerRepository;
    private final PaymentMethodRepository paymentMethodRepository;
    private final PaymentRepository paymentRepository;
    private final Clock clock;

    /**
     * Constructor injection.
     *
     * @param customerRepository      customer repository
     * @param paymentMethodRepository payment method repository
     * @param paymentRepository       payment repository
     * @param clock                   application clock
     */
    public PaymentMethodService(CustomerRepository customerRepository, PaymentMethodRepository paymentMethodRepository,
                                PaymentRepository paymentRepository, Clock clock) {
        this.customerRepository = customerRepository;
        this.paymentMethodRepository = paymentMethodRepository;
        this.paymentRepository = paymentRepository;
        this.clock = clock;
    }

    /**
     * Lists a customer's payment methods.
     *
     * @param customerId customer id
     * @return masked payment methods
     */
    public List<PaymentMethodResponse> list(Long customerId) {
        requireCustomer(customerId);
        return paymentMethodRepository.findByCustomerIdOrderByIdAsc(customerId).stream()
                .map(PaymentMethodResponse::from).toList();
    }

    /**
     * Reads one payment method of a customer.
     *
     * @param customerId customer id
     * @param id         payment method id
     * @return the masked payment method
     */
    public PaymentMethodResponse get(Long customerId, Long id) {
        return PaymentMethodResponse.from(find(customerId, id));
    }

    /**
     * Registers a tokenised payment method. The first method of a customer always becomes the default.
     *
     * @param customerId customer id
     * @param request    validated body
     * @return the new payment method
     * @throws ConflictException if the token is already registered
     */
    @Transactional
    public PaymentMethodResponse add(Long customerId, PaymentMethodRequest request) {
        Customer customer = customerRepository.findByIdForceIncrement(customerId)
                .orElseThrow(() -> customerNotFound(customerId));
        if (paymentMethodRepository.existsByToken(request.token())) {
            throw new ConflictException("This payment method token is already registered");
        }
        PaymentMethod method = new PaymentMethod(request.type(), request.token(), request.brand(), request.last4(),
                request.expiryMonth(), request.expiryYear(), request.holderName());
        boolean makeDefault = Boolean.TRUE.equals(request.makeDefault())
                || paymentMethodRepository.findByCustomerIdOrderByIdAsc(customerId).isEmpty();
        method.setDefaultMethod(makeDefault);
        customer.addPaymentMethod(method);
        PaymentMethod saved = paymentMethodRepository.saveAndFlush(method);
        if (makeDefault) {
            paymentMethodRepository.clearOtherDefaults(customerId, saved.getId());
        }
        log.info("Added payment method {} to customer {}", saved.getId(), customerId);
        return PaymentMethodResponse.from(saved);
    }

    /**
     * Makes one method the default and clears the flag on all others (bulk UPDATE).
     *
     * @param customerId customer id
     * @param id         payment method id
     * @return the updated method
     */
    @Transactional
    public PaymentMethodResponse makeDefault(Long customerId, Long id) {
        PaymentMethod method = find(customerId, id);
        if (!method.isEnabled()) {
            throw new ConflictException("A disabled payment method cannot be the default");
        }
        method.setDefaultMethod(true);
        paymentMethodRepository.saveAndFlush(method);
        paymentMethodRepository.clearOtherDefaults(customerId, id);
        return PaymentMethodResponse.from(find(customerId, id));
    }

    /**
     * Enables or disables a payment method.
     *
     * @param customerId customer id
     * @param id         payment method id
     * @param enabled    new value
     * @return the updated method
     */
    @Transactional
    public PaymentMethodResponse setEnabled(Long customerId, Long id, boolean enabled) {
        PaymentMethod method = find(customerId, id);
        method.setEnabled(enabled);
        if (!enabled) {
            method.setDefaultMethod(false);
        }
        paymentMethodRepository.flush();
        return PaymentMethodResponse.from(method);
    }

    /**
     * Deletes an unused payment method. Methods referenced by payments must be disabled instead.
     *
     * @param customerId customer id
     * @param id         payment method id
     */
    @Transactional
    public void delete(Long customerId, Long id) {
        Customer customer = customerRepository.findByIdForceIncrement(customerId)
                .orElseThrow(() -> customerNotFound(customerId));
        PaymentMethod method = find(customerId, id);
        if (paymentRepository.existsByPaymentMethodId(id)) {
            throw new ConflictException("Payment method " + id + " is used by payments; disable it instead");
        }
        customer.removePaymentMethod(method);
    }

    /**
     * Deletes the customer's expired, unused cards with one bulk DELETE.
     *
     * @param customerId customer id
     * @return number deleted
     */
    @Transactional
    public BulkOperationResult deleteExpired(Long customerId) {
        requireCustomer(customerId);
        YearMonth now = YearMonth.now(clock);
        int deleted = paymentMethodRepository.deleteExpiredUnused(customerId, now.getYear(), now.getMonthValue());
        return new BulkOperationResult("expired-payment-method-delete", deleted);
    }

    private PaymentMethod find(Long customerId, Long id) {
        return paymentMethodRepository.findByIdAndCustomerId(id, customerId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Payment method " + id + " not found for customer " + customerId));
    }

    private void requireCustomer(Long customerId) {
        if (!customerRepository.existsById(customerId)) {
            throw customerNotFound(customerId);
        }
    }

    private static ResourceNotFoundException customerNotFound(Long id) {
        return new ResourceNotFoundException("Customer " + id + " not found");
    }
}
