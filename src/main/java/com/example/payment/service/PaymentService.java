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
import com.example.payment.config.PaymentProperties;
import com.example.payment.dto.BulkOperationResult;
import com.example.payment.dto.CaptureRequest;
import com.example.payment.dto.CancelRequest;
import com.example.payment.dto.PageResponse;
import com.example.payment.dto.PaymentPatchRequest;
import com.example.payment.dto.PaymentRequest;
import com.example.payment.dto.PaymentResponse;
import com.example.payment.entity.Customer;
import com.example.payment.entity.CustomerStatus;
import com.example.payment.entity.Merchant;
import com.example.payment.entity.MerchantStatus;
import com.example.payment.entity.Payment;
import com.example.payment.entity.PaymentMethod;
import com.example.payment.entity.PaymentStatus;
import com.example.payment.entity.TransactionType;
import com.example.payment.exception.IdempotencyConflictException;
import com.example.payment.exception.InvalidPaymentStateException;
import com.example.payment.exception.InvalidReferenceException;
import com.example.payment.exception.PaymentDeclinedException;
import com.example.payment.exception.PreconditionRequiredException;
import com.example.payment.exception.ResourceNotFoundException;
import com.example.payment.repository.CustomerRepository;
import com.example.payment.repository.MerchantRepository;
import com.example.payment.repository.PaymentMethodRepository;
import com.example.payment.repository.PaymentRepository;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/**
 * The payment life cycle: create (idempotent), authorize, capture, cancel, settle, plus queries and
 * housekeeping.
 *
 * <p><b>Concurrency strategy, per action:</b></p>
 * <ul>
 *   <li><b>authorize / cancel / PATCH</b>: optimistic locking with {@code @Version}. Two concurrent
 *       requests both read version N; the first commit wins, the second fails with 409.</li>
 *   <li><b>capture</b>: pessimistic {@code SELECT ... FOR UPDATE}, so money is never taken twice.</li>
 *   <li><b>settlement batch</b>: one bulk UPDATE guarded by {@code status = CAPTURED}, so it is idempotent.</li>
 * </ul>
 *
 * <p>Every state change also appends a ledger entry through {@link LedgerService#record}, in the same
 * transaction.</p>
 */
@Service
@Transactional(readOnly = true)
public class PaymentService {

    private static final Logger log = LoggerFactory.getLogger(PaymentService.class);

    /**
     * Result of {@link #create}.
     *
     * @param payment  the payment
     * @param replayed {@code true} if an earlier request with the same Idempotency-Key created it
     */
    public record CreateResult(PaymentResponse payment, boolean replayed) {
    }

    private final PaymentRepository paymentRepository;
    private final CustomerRepository customerRepository;
    private final MerchantRepository merchantRepository;
    private final PaymentMethodRepository paymentMethodRepository;
    private final PaymentGateway gateway;
    private final LedgerService ledgerService;
    private final PaymentFailureRecorder failureRecorder;
    private final PaymentProperties properties;
    private final Clock clock;

    /**
     * Constructor injection.
     *
     * @param paymentRepository       payment repository
     * @param customerRepository      customer repository
     * @param merchantRepository      merchant repository
     * @param paymentMethodRepository payment method repository
     * @param gateway                 card network port
     * @param ledgerService           ledger writer
     * @param failureRecorder         persists declines in their own transaction
     * @param properties              payment settings
     * @param clock                   application clock
     */
    @SuppressWarnings("java:S107")   // a service with many collaborators; a parameter object would only hide them
    public PaymentService(PaymentRepository paymentRepository, CustomerRepository customerRepository,
                          MerchantRepository merchantRepository, PaymentMethodRepository paymentMethodRepository,
                          PaymentGateway gateway, LedgerService ledgerService, PaymentFailureRecorder failureRecorder,
                          PaymentProperties properties, Clock clock) {
        this.paymentRepository = paymentRepository;
        this.customerRepository = customerRepository;
        this.merchantRepository = merchantRepository;
        this.paymentMethodRepository = paymentMethodRepository;
        this.gateway = gateway;
        this.ledgerService = ledgerService;
        this.failureRecorder = failureRecorder;
        this.properties = properties;
        this.clock = clock;
    }

    /**
     * Creates a payment, idempotently.
     *
     * <ul>
     *   <li>New key: validates the references and saves an INITIATED payment.</li>
     *   <li>Known key with the same request: returns the existing payment ({@code replayed = true}).</li>
     *   <li>Known key with a different request: {@link IdempotencyConflictException}.</li>
     * </ul>
     *
     * @param request        validated body
     * @param idempotencyKey value of the {@code Idempotency-Key} header
     * @return the payment and whether it was replayed
     */
    @Transactional
    public CreateResult create(PaymentRequest request, String idempotencyKey) {
        Optional<Payment> existing = paymentRepository.findByIdempotencyKey(idempotencyKey);
        if (existing.isPresent()) {
            Payment p = existing.get();
            if (!sameRequest(p, request)) {
                throw new IdempotencyConflictException(
                        "Idempotency-Key was already used for a different payment request");
            }
            return new CreateResult(PaymentResponse.from(p), true);
        }
        Customer customer = customerRepository.findById(request.customerId())
                .orElseThrow(() -> new InvalidReferenceException("Customer " + request.customerId() + " does not exist"));
        if (customer.getStatus() != CustomerStatus.ACTIVE) {
            throw new InvalidReferenceException("Customer " + customer.getId() + " is " + customer.getStatus());
        }
        Merchant merchant = merchantRepository.findById(request.merchantId())
                .orElseThrow(() -> new InvalidReferenceException("Merchant " + request.merchantId() + " does not exist"));
        if (merchant.getStatus() != MerchantStatus.ACTIVE) {
            throw new InvalidReferenceException("Merchant " + merchant.getId() + " is " + merchant.getStatus());
        }
        PaymentMethod method = paymentMethodRepository.findByIdAndCustomerId(request.paymentMethodId(), customer.getId())
                .orElseThrow(() -> new InvalidReferenceException("Payment method " + request.paymentMethodId()
                        + " does not belong to customer " + customer.getId()));
        if (!method.isEnabled()) {
            throw new InvalidReferenceException("Payment method " + method.getId() + " is disabled");
        }
        Payment saved = paymentRepository.save(new Payment(customer, merchant, method, request.amount(),
                request.currency(), idempotencyKey, request.description()));
        paymentRepository.flush();
        log.info("Created payment {} for {} {} with {}", saved.getPaymentRef(), saved.getAmount(), saved.getCurrency(),
                method.getMaskedNumber());
        return new CreateResult(PaymentResponse.from(saved), false);
    }

    /**
     * Reads one payment with its associations.
     *
     * @param id payment id
     * @return the payment
     */
    public PaymentResponse get(Long id) {
        return PaymentResponse.from(findDetailed(id));
    }

    /**
     * Reads one payment by public reference (named query).
     *
     * @param paymentRef public reference
     * @return the payment
     */
    public PaymentResponse getByRef(String paymentRef) {
        return paymentRepository.findByPaymentRef(paymentRef.toUpperCase(Locale.ROOT)).map(PaymentResponse::from)
                .orElseThrow(() -> new ResourceNotFoundException("Payment " + paymentRef + " not found"));
    }

    /**
     * Searches payments.
     *
     * @param criteria filters
     * @param pageable page, size and sort
     * @return one page
     */
    public PageResponse<PaymentResponse> search(PaymentSearchCriteria criteria, Pageable pageable) {
        String currency = criteria.currency() == null ? null : criteria.currency().toUpperCase(Locale.ROOT);
        return PageResponse.from(paymentRepository.search(criteria.status(), criteria.customerId(),
                criteria.merchantId(), currency, criteria.minAmount(), criteria.maxAmount(), criteria.from(),
                criteria.to(), pageable), PaymentResponse::from);
    }

    /**
     * Number of payments in a status (named query).
     *
     * @param status status
     * @return count
     */
    public long countByStatus(PaymentStatus status) {
        return paymentRepository.countByStatus(status);
    }

    /**
     * Changes the description. {@code If-Match} is <b>mandatory</b> here (428 without it), showing the
     * stricter variant of HTTP optimistic locking.
     *
     * @param id              payment id
     * @param request         validated body
     * @param expectedVersion version from {@code If-Match}
     * @return the updated payment
     */
    @Transactional
    public PaymentResponse patch(Long id, PaymentPatchRequest request, Long expectedVersion) {
        if (expectedVersion == null) {
            throw new PreconditionRequiredException("PATCH /payments/{id} requires an If-Match header with the ETag");
        }
        Payment p = findDetailed(id);
        VersionCheck.check(expectedVersion, p);
        p.setDescription(request.description());
        paymentRepository.flush();
        return PaymentResponse.from(p);
    }

    /**
     * INITIATED to AUTHORIZED via the gateway. A decline is persisted (FAILED) in a separate
     * {@code REQUIRES_NEW} transaction and then reported as 402.
     *
     * @param id payment id
     * @return the authorized payment
     * @throws PaymentDeclinedException when the gateway declines
     */
    @Transactional
    public PaymentResponse authorize(Long id) {
        Payment p = findDetailed(id);
        if (!p.getStatus().canTransitionTo(PaymentStatus.AUTHORIZED)) {
            throw new InvalidPaymentStateException("Cannot authorize a payment in status " + p.getStatus());
        }
        AuthorizationResult result = gateway.authorize(p);
        if (!result.approved()) {
            failureRecorder.markFailed(id, result.declineReason());
            log.info("Payment {} declined: {}", p.getPaymentRef(), result.declineReason());
            throw new PaymentDeclinedException("Payment declined: " + result.declineReason());
        }
        p.authorize(result.authorizationCode(), Instant.now(clock));
        ledgerService.record(p, null, TransactionType.AUTHORIZATION, p.getAmount(),
                "Authorization " + result.authorizationCode());
        paymentRepository.flush();
        return PaymentResponse.from(p);
    }

    /**
     * AUTHORIZED to CAPTURED under a pessimistic row lock.
     *
     * @param id      payment id
     * @param request optional partial amount
     * @return the captured payment
     */
    @Transactional
    public PaymentResponse capture(Long id, CaptureRequest request) {
        Payment p = paymentRepository.findByIdForUpdate(id).orElseThrow(() -> notFound(id));
        BigDecimal captured = p.capture(request == null ? null : request.amount(), Instant.now(clock));
        ledgerService.record(p, null, TransactionType.CAPTURE, captured,
                captured.compareTo(p.getAmount()) < 0 ? "Partial capture" : "Capture");
        paymentRepository.flush();
        return PaymentResponse.from(p);
    }

    /**
     * INITIATED/AUTHORIZED to CANCELLED; voids the authorization if there was one.
     *
     * @param id      payment id
     * @param request optional reason
     * @return the cancelled payment
     */
    @Transactional
    public PaymentResponse cancel(Long id, CancelRequest request) {
        Payment p = findDetailed(id);
        boolean voided = p.cancel(request == null ? null : request.reason());
        if (voided) {
            ledgerService.record(p, null, TransactionType.VOID, p.getAmount(), "Authorization voided");
        }
        paymentRepository.flush();
        return PaymentResponse.from(p);
    }

    /**
     * CAPTURED to SETTLED for one payment.
     *
     * @param id payment id
     * @return the settled payment
     */
    @Transactional
    public PaymentResponse settle(Long id) {
        Payment p = findDetailed(id);
        p.settle(Instant.now(clock));
        ledgerService.record(p, null, TransactionType.SETTLEMENT, p.getCapturedAmount(), "Manual settlement");
        paymentRepository.flush();
        return PaymentResponse.from(p);
    }

    /**
     * Settlement batch: settles every payment captured more than {@code payment.settlement.delay-hours} ago
     * with one bulk UPDATE, then writes a ledger entry per payment.
     *
     * <p>{@code isolation = READ_COMMITTED} is stated explicitly (it is the default of PostgreSQL and H2):
     * the batch only needs to see committed captures, and the {@code status = CAPTURED} guard in the UPDATE
     * protects against a concurrent run.</p>
     *
     * @return number of payments settled
     */
    @Transactional(isolation = Isolation.READ_COMMITTED, timeout = 30)
    public BulkOperationResult settleBatch() {
        // Truncate to the database's microsecond precision so the settledAt check below compares equal values.
        Instant now = Instant.now(clock).truncatedTo(ChronoUnit.MICROS);
        Instant cutoff = now.minus(Duration.ofHours(properties.settlement().delayHours()));
        List<Long> ids = paymentRepository.findIdsReadyForSettlement(cutoff);
        if (ids.isEmpty()) {
            return new BulkOperationResult("settlement", 0);
        }
        int settled = paymentRepository.markSettled(ids, now, JpaConfig.DEFAULT_AUDITOR);
        for (Payment p : paymentRepository.findAllById(ids)) {
            if (p.getStatus() == PaymentStatus.SETTLED && now.equals(p.getSettledAt())) {
                ledgerService.record(p, null, TransactionType.SETTLEMENT, p.getCapturedAmount(), "Settlement batch");
            }
        }
        log.info("Settlement batch settled {} payment(s)", settled);
        return new BulkOperationResult("settlement", settled);
    }

    /**
     * Marks payments that stayed INITIATED longer than {@code olderThanHours} as FAILED (bulk UPDATE).
     *
     * @param olderThanHours age limit
     * @return number expired
     */
    @Transactional
    public BulkOperationResult expireStale(int olderThanHours) {
        Instant now = Instant.now(clock);
        int expired = paymentRepository.expireStaleInitiated(now.minus(Duration.ofHours(olderThanHours)), now,
                JpaConfig.DEFAULT_AUDITOR);
        return new BulkOperationResult("expire-initiated", expired);
    }

    /**
     * Deletes old FAILED/CANCELLED payments without ledger entries or refunds (bulk DELETE).
     *
     * @param olderThanDays age limit
     * @return number deleted
     */
    @Transactional
    public BulkOperationResult purge(int olderThanDays) {
        int deleted = paymentRepository.purgeClosedPayments(Instant.now(clock).minus(Duration.ofDays(olderThanDays)));
        return new BulkOperationResult("purge-closed-payments", deleted);
    }

    /**
     * Deletes one payment that never got past INITIATED.
     *
     * @param id payment id
     */
    @Transactional
    public void delete(Long id) {
        Payment p = paymentRepository.findById(id).orElseThrow(() -> notFound(id));
        if (p.getStatus() != PaymentStatus.INITIATED) {
            throw new InvalidPaymentStateException(
                    "Only INITIATED payments can be deleted; this one is " + p.getStatus() + " (cancel it instead)");
        }
        paymentRepository.delete(p);
    }

    /**
     * Actions allowed in the payment's current status (for the {@code OPTIONS} endpoint).
     *
     * @param id payment id
     * @return action names such as {@code authorize}, {@code capture}, {@code refund}
     */
    public Set<String> allowedActions(Long id) {
        Payment p = paymentRepository.findById(id).orElseThrow(() -> notFound(id));
        Set<String> actions = new LinkedHashSet<>();
        PaymentStatus s = p.getStatus();
        if (s.canTransitionTo(PaymentStatus.AUTHORIZED)) {
            actions.add("authorize");
        }
        if (s.canTransitionTo(PaymentStatus.CAPTURED)) {
            actions.add("capture");
        }
        if (s.canTransitionTo(PaymentStatus.CANCELLED)) {
            actions.add("cancel");
        }
        if (s.canTransitionTo(PaymentStatus.SETTLED)) {
            actions.add("settle");
        }
        if (s.isRefundable() && p.getRefundableAmount().signum() > 0) {
            actions.add("refund");
        }
        return actions;
    }

    /**
     * Current status of a payment (lightweight existence check for {@code HEAD}).
     *
     * @param id payment id
     * @return the status
     */
    public PaymentStatus status(Long id) {
        return paymentRepository.findById(id).map(Payment::getStatus).orElseThrow(() -> notFound(id));
    }

    /**
     * Payments above their merchant's average (subquery).
     *
     * @return payments
     */
    public List<PaymentResponse> aboveMerchantAverage() {
        return paymentRepository.findAboveMerchantAverage().stream().map(PaymentResponse::from).toList();
    }

    private static boolean sameRequest(Payment p, PaymentRequest r) {
        return p.getCustomer().getId().equals(r.customerId())
                && p.getMerchant().getId().equals(r.merchantId())
                && p.getPaymentMethod().getId().equals(r.paymentMethodId())
                && p.getAmount().compareTo(r.amount()) == 0
                && p.getCurrency().equalsIgnoreCase(r.currency());
    }

    private Payment findDetailed(Long id) {
        return paymentRepository.findDetailedById(id).orElseThrow(() -> notFound(id));
    }

    private static ResourceNotFoundException notFound(Long id) {
        return new ResourceNotFoundException("Payment " + id + " not found");
    }
}
