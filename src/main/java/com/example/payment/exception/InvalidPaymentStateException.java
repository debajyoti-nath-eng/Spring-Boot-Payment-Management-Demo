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
package com.example.payment.exception;

/**
 * Thrown when a payment action is not allowed in the payment's current status (see {@link com.example.payment.entity.PaymentStatus}), or an amount exceeds what may be captured or refunded.
 *
 * <p>Mapped by {@link GlobalExceptionHandler} to <b>409 Conflict</b>. The message is written for API clients and
 * is shown in the problem detail's {@code detail} field, so it must never contain internal data.</p>
 */
public class InvalidPaymentStateException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    /**
     * Creates the exception.
     *
     * @param message client-safe explanation
     */
    public InvalidPaymentStateException(String message) {
        super(message);
    }
}
