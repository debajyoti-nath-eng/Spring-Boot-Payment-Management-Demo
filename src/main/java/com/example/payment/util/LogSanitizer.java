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
package com.example.payment.util;

import java.util.regex.Pattern;

/**
 * <b>Safe logging helper</b>: prevents log injection / log forging (CWE-117) and keeps card-number-like
 * values out of the logs (PCI DSS requirement 3: never store or log a full card number).
 *
 * <p>Any value that came from a client (headers, query parameters, body fields) is passed through
 * {@link #sanitize(String)} before it is logged:</p>
 * <ol>
 *   <li>runs of 13 to 19 digits (optionally separated by spaces or dashes), the shape of a card number, are
 *       replaced by {@code [REDACTED-PAN]};</li>
 *   <li>carriage returns, line feeds and other control characters are replaced by {@code _}, so an attacker
 *       cannot start a fake log line;</li>
 *   <li>the value is truncated, so it cannot flood the log.</li>
 * </ol>
 */
public final class LogSanitizer {

    /** Longest value written to the log. */
    static final int MAX_LENGTH = 200;

    /** Replacement text for anything that looks like a card number. */
    static final String PAN_MASK = "[REDACTED-PAN]";

    /** 13 to 19 digits, optionally separated by single spaces or dashes. */
    private static final Pattern PAN_LIKE = Pattern.compile("\\d(?:[ -]?\\d){12,18}");

    private LogSanitizer() {
    }

    /**
     * Makes an untrusted value safe to log.
     *
     * @param value untrusted value, may be {@code null}
     * @return a single-line, length-limited, PAN-masked copy ({@code "null"} for {@code null})
     */
    public static String sanitize(String value) {
        if (value == null) {
            return "null";
        }
        String masked = PAN_LIKE.matcher(value).replaceAll(PAN_MASK);
        String limited = masked.length() > MAX_LENGTH ? masked.substring(0, MAX_LENGTH) + "..." : masked;
        StringBuilder sb = new StringBuilder(limited.length());
        for (char c : limited.toCharArray()) {
            sb.append(Character.isISOControl(c) ? '_' : c);
        }
        return sb.toString();
    }
}
