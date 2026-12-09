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

import com.example.payment.config.PaymentProperties;
import com.example.payment.entity.CustomerStatus;
import com.example.payment.entity.Payment;
import com.example.payment.entity.PaymentMethod;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.YearMonth;
import org.springframework.stereotype.Component;

/**
 * A deterministic, offline stand-in for a card network. It never contacts any real system.
 *
 * <p>Decline rules (checked in this order):</p>
 * <ol>
 *   <li>the customer is not ACTIVE;</li>
 *   <li>the payment method is disabled;</li>
 *   <li>the card has expired;</li>
 *   <li>the amount is above {@code payment.gateway.max-amount}.</li>
 * </ol>
 * <p>Otherwise it approves with a random 6-character authorization code. {@link SecureRandom} is used
 * (not {@code java.util.Random}) because authorization codes must not be predictable.</p>
 */
@Component
public class SimulatedPaymentGateway implements PaymentGateway {

    private final PaymentProperties properties;
    private final Clock clock;
    private final SecureRandom random = new SecureRandom();

    /**
     * Constructor injection.
     *
     * @param properties configured gateway rules
     * @param clock      application clock
     */
    public SimulatedPaymentGateway(PaymentProperties properties, Clock clock) {
        this.properties = properties;
        this.clock = clock;
    }

    @Override
    public AuthorizationResult authorize(Payment payment) {
        PaymentMethod method = payment.getPaymentMethod();
        if (payment.getCustomer().getStatus() != CustomerStatus.ACTIVE) {
            return AuthorizationResult.declined("Customer account is " + payment.getCustomer().getStatus());
        }
        if (!method.isEnabled()) {
            return AuthorizationResult.declined("Payment method is disabled");
        }
        if (method.isExpired(YearMonth.now(clock))) {
            return AuthorizationResult.declined("Card expired");
        }
        if (payment.getAmount().compareTo(properties.gateway().maxAmount()) > 0) {
            return AuthorizationResult.declined("Amount exceeds the authorization limit");
        }
        return AuthorizationResult.approved("A" + (10000 + random.nextInt(90000)));
    }
}
