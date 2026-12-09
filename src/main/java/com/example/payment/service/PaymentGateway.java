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

import com.example.payment.entity.Payment;

/**
 * Port to the card network / payment service provider.
 *
 * <p>Coding against an interface lets the real integration be swapped in later and lets unit tests mock
 * it. This POC ships only {@link SimulatedPaymentGateway}.</p>
 */
public interface PaymentGateway {

    /**
     * Asks the network to reserve the payment's amount on its payment method.
     *
     * @param payment the payment, with customer, merchant and payment method loaded
     * @return approval with an authorization code, or a decline with a reason
     */
    AuthorizationResult authorize(Payment payment);
}
