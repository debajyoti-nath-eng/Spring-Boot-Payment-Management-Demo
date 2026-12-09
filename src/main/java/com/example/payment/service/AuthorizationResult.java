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

/**
 * Answer of the {@link PaymentGateway}.
 *
 * @param approved          whether the funds were reserved
 * @param authorizationCode network code when approved, otherwise {@code null}
 * @param declineReason     reason when declined, otherwise {@code null}
 */
public record AuthorizationResult(boolean approved, String authorizationCode, String declineReason) {

    /**
     * Builds an approval.
     *
     * @param code authorization code
     * @return approved result
     */
    public static AuthorizationResult approved(String code) {
        return new AuthorizationResult(true, code, null);
    }

    /**
     * Builds a decline.
     *
     * @param reason decline reason
     * @return declined result
     */
    public static AuthorizationResult declined(String reason) {
        return new AuthorizationResult(false, null, reason);
    }
}
