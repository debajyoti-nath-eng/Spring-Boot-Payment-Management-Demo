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
package com.example.payment.entity;

/**
 * Card scheme of a card {@link PaymentMethod}.
 */
public enum CardBrand {
    /** Visa. */
    VISA,
    /** Mastercard. */
    MASTERCARD,
    /** American Express. */
    AMEX,
    /** RuPay (India). */
    RUPAY,
    /** Discover. */
    DISCOVER
}
