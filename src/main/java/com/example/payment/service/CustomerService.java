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

import com.example.payment.config.JpaConfig;
import com.example.payment.dto.BulkOperationResult;
import com.example.payment.dto.BulkStatusRequest;
import com.example.payment.dto.CustomerPatchRequest;
import com.example.payment.dto.CustomerRequest;
import com.example.payment.dto.CustomerResponse;
import com.example.payment.dto.PageResponse;
import com.example.payment.dto.PaymentMethodResponse;
import com.example.payment.dto.PaymentResponse;
import com.example.payment.entity.Customer;
import com.example.payment.entity.CustomerStatus;
import com.example.payment.exception.ConflictException;
import com.example.payment.exception.ResourceNotFoundException;
import com.example.payment.repository.CustomerRepository;
import com.example.payment.repository.PaymentRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Business logic for customers.
 *
 * <p><b>Spring feature: {@code @Transactional} at class level with {@code readOnly = true}.</b> Every
 * public method runs in a read-only transaction (Hibernate skips dirty checking and flushing, and the JDBC
 * driver may route to a replica). Methods that write override it with a plain {@code @Transactional}.
 * Inside a write transaction, changes to managed entities are saved automatically at commit ("dirty
 * checking"); no explicit {@code save} is needed for updates.</p>
 */
@Service
@Transactional(readOnly = true)
public class CustomerService {

    private static final Logger log = LoggerFactory.getLogger(CustomerService.class);

    private final CustomerRepository customerRepository;
    private final PaymentRepository paymentRepository;
    private final Clock clock;

    /**
     * Constructor injection (the recommended style: dependencies are final and the class is easy to test).
     *
     * @param customerRepository customer repository
     * @param paymentRepository  payment repository
     * @param clock              application clock
     */
    public CustomerService(CustomerRepository customerRepository, PaymentRepository paymentRepository, Clock clock) {
        this.customerRepository = customerRepository;
        this.paymentRepository = paymentRepository;
        this.clock = clock;
    }

    /**
     * Searches customers.
     *
     * @param status   status filter or {@code null}
     * @param country  country filter or {@code null}
     * @param text     text filter or {@code null}
     * @param pageable page, size and sort
     * @return one page
     */
    public PageResponse<CustomerResponse> search(CustomerStatus status, String country, String text, Pageable pageable) {
        String normalizedCountry = country == null ? null : country.toUpperCase(Locale.ROOT);
        String normalizedText = text == null || text.isBlank() ? null : text.trim();
        return PageResponse.from(customerRepository.search(status, normalizedCountry, normalizedText, pageable),
                CustomerResponse::from);
    }

    /**
     * Reads one customer, optionally with payment methods (fetch join).
     *
     * @param id                    customer id
     * @param withPaymentMethods    include payment methods
     * @return the customer
     */
    public CustomerResponse get(Long id, boolean withPaymentMethods) {
        if (withPaymentMethods) {
            Customer c = customerRepository.findWithPaymentMethodsById(id).orElseThrow(() -> notFound(id));
            List<PaymentMethodResponse> methods = c.getPaymentMethods().stream().map(PaymentMethodResponse::from).toList();
            return CustomerResponse.from(c, methods);
        }
        return CustomerResponse.from(find(id));
    }

    /**
     * Whether an e-mail address is registered (for {@code HEAD /customers?email=}).
     *
     * @param email e-mail address
     * @return {@code true} if a customer uses it
     */
    public boolean existsByEmail(String email) {
        return customerRepository.existsByEmailIgnoreCase(email);
    }

    /**
     * Creates a customer.
     *
     * @param request validated body
     * @return the new customer
     * @throws ConflictException if the e-mail is taken
     */
    @Transactional
    public CustomerResponse create(CustomerRequest request) {
        if (customerRepository.existsByEmailIgnoreCase(request.email())) {
            throw new ConflictException("A customer with this e-mail already exists");
        }
        Customer saved = customerRepository.save(
                new Customer(request.fullName(), request.email(), request.phone(), request.countryCode()));
        log.info("Created customer {}", saved.getId());
        return CustomerResponse.from(saved);
    }

    /**
     * Replaces a customer's details (PUT).
     *
     * @param id              customer id
     * @param request         validated body
     * @param expectedVersion version from {@code If-Match}, or {@code null}
     * @return the updated customer
     */
    @Transactional
    public CustomerResponse replace(Long id, CustomerRequest request, Long expectedVersion) {
        Customer c = find(id);
        VersionCheck.check(expectedVersion, c);
        ensureEmailFree(request.email(), id);
        c.updateDetails(request.fullName(), request.email(), request.phone(), request.countryCode());
        customerRepository.flush();   // flush now so the response carries the incremented version
        return CustomerResponse.from(c);
    }

    /**
     * Applies a partial update (PATCH): only non-null fields change.
     *
     * @param id              customer id
     * @param patch           validated body
     * @param expectedVersion version from {@code If-Match}, or {@code null}
     * @return the updated customer
     */
    @Transactional
    public CustomerResponse patch(Long id, CustomerPatchRequest patch, Long expectedVersion) {
        Customer c = find(id);
        VersionCheck.check(expectedVersion, c);
        if (patch.email() != null) {
            ensureEmailFree(patch.email(), id);
        }
        c.updateDetails(
                patch.fullName() != null ? patch.fullName() : c.getFullName(),
                patch.email() != null ? patch.email() : c.getEmail(),
                patch.phone() != null ? patch.phone() : c.getPhone(),
                patch.countryCode() != null ? patch.countryCode() : c.getCountryCode());
        customerRepository.flush();
        return CustomerResponse.from(c);
    }

    /**
     * Deletes a customer that has no payments (their payment methods are removed by cascade).
     *
     * @param id              customer id
     * @param expectedVersion version from {@code If-Match}, or {@code null}
     * @throws ConflictException if the customer has payments
     */
    @Transactional
    public void delete(Long id, Long expectedVersion) {
        Customer c = find(id);
        VersionCheck.check(expectedVersion, c);
        if (paymentRepository.existsByCustomerId(id)) {
            throw new ConflictException("Customer " + id + " has payments and cannot be deleted; close it instead");
        }
        customerRepository.delete(c);
    }

    /**
     * Changes the status of many customers with one bulk UPDATE.
     *
     * @param request ids and new status
     * @return number of customers changed
     */
    @Transactional
    public BulkOperationResult bulkUpdateStatus(BulkStatusRequest request) {
        int updated = customerRepository.bulkUpdateStatus(request.ids(), request.status(), Instant.now(clock),
                JpaConfig.DEFAULT_AUDITOR);
        log.info("Bulk status change to {}: {} customer(s)", request.status(), updated);
        return new BulkOperationResult("customer-status-update", updated);
    }

    /**
     * Customers without payments (subquery).
     *
     * @return customers
     */
    public List<CustomerResponse> withoutPayments() {
        return customerRepository.findCustomersWithoutPayments().stream().map(CustomerResponse::from).toList();
    }

    /**
     * Payments of one customer with dynamic sorting.
     *
     * @param id   customer id
     * @param sort sort order
     * @return payments
     */
    public List<PaymentResponse> payments(Long id, Sort sort) {
        if (!customerRepository.existsById(id)) {
            throw notFound(id);
        }
        return paymentRepository.findByCustomer(id, sort).stream().map(PaymentResponse::from).toList();
    }

    private void ensureEmailFree(String email, Long id) {
        if (customerRepository.existsByEmailIgnoreCaseAndIdNot(email, id)) {
            log.info("Rejected duplicate e-mail for customer {}", id);   // the e-mail itself is personal data: not logged
            throw new ConflictException("A customer with this e-mail already exists");
        }
    }

    private Customer find(Long id) {
        return customerRepository.findById(id).orElseThrow(() -> notFound(id));
    }

    private static ResourceNotFoundException notFound(Long id) {
        return new ResourceNotFoundException("Customer " + id + " not found");
    }
}
