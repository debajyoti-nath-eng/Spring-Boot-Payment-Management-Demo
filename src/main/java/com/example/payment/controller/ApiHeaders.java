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
package com.example.payment.controller;

/**
 * Names of the custom HTTP headers used by this API, in one place so controllers, tests and the OpenAPI
 * documentation agree.
 */
public final class ApiHeaders {

    /**
     * Client-chosen key that makes a POST safe to retry (IETF draft "The Idempotency-Key HTTP Header Field").
     * Repeating a request with the same key returns the original result instead of paying twice.
     */
    public static final String IDEMPOTENCY_KEY = "Idempotency-Key";

    /** Response header set to {@code true} when the response is a replay of an earlier idempotent request. */
    public static final String IDEMPOTENT_REPLAYED = "Idempotent-Replayed";

    /** Correlation id echoed by {@code CorrelationIdFilter}. */
    public static final String CORRELATION_ID = "X-Correlation-Id";

    /** Total number of matching items for list endpoints. */
    public static final String TOTAL_COUNT = "X-Total-Count";

    /** Comma-separated actions allowed in the current payment status (OPTIONS / HEAD). */
    public static final String ALLOWED_ACTIONS = "X-Allowed-Actions";

    /** Current payment status (HEAD). */
    public static final String PAYMENT_STATUS = "X-Payment-Status";

    /** Media type of a JSON merge patch (RFC 7396). */
    public static final String MERGE_PATCH_JSON = "application/merge-patch+json";

    /** Pattern of an acceptable Idempotency-Key: 8-64 letters, digits, dashes or underscores. */
    public static final String IDEMPOTENCY_KEY_PATTERN = "^[A-Za-z0-9_-]{8,64}$";

    private ApiHeaders() {
    }
}
