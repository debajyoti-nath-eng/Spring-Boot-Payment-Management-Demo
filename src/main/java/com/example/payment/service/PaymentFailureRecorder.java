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

import com.example.payment.repository.PaymentRepository;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Persists a decline even though the surrounding request fails.
 *
 * <p><b>Transaction propagation {@code REQUIRES_NEW}:</b> Spring suspends the caller's transaction and runs
 * this method in a brand-new one that commits on its own. {@code PaymentService.authorize} calls it and then
 * throws {@code PaymentDeclinedException}; the caller's transaction rolls back, but the FAILED status written
 * here stays.</p>
 *
 * <p>It is a separate bean on purpose: {@code @Transactional} works through a Spring proxy, so a call from
 * one method to another inside the same class would bypass the proxy and ignore the annotation.</p>
 */
@Component
public class PaymentFailureRecorder {

    private final PaymentRepository paymentRepository;

    /**
     * Constructor injection.
     *
     * @param paymentRepository payment repository
     */
    public PaymentFailureRecorder(PaymentRepository paymentRepository) {
        this.paymentRepository = paymentRepository;
    }

    /**
     * Moves the payment to FAILED in its own transaction.
     *
     * @param paymentId payment id
     * @param reason    decline reason
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void markFailed(Long paymentId, String reason) {
        paymentRepository.findById(paymentId).ifPresent(p -> p.fail(reason));
    }
}
