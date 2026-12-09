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

import com.example.payment.exception.PreconditionFailedException;

/**
 * Helpers for <b>HTTP caching / concurrency headers</b> based on the entity's {@code @Version}.
 *
 * <ul>
 *   <li>{@code ETag: "3"}: sent on every single-resource response; identifies version 3.</li>
 *   <li>{@code If-None-Match: "3"} on GET: if still version 3 the server answers <b>304 Not Modified</b>
 *       with no body, saving bandwidth.</li>
 *   <li>{@code If-Match: "3"} on PUT/PATCH/DELETE: the change is applied only if the resource is still
 *       version 3, otherwise <b>412 Precondition Failed</b> (optimistic locking over HTTP).</li>
 * </ul>
 */
public final class ETags {

    private ETags() {
    }

    /**
     * Formats an entity version as a strong HTTP entity tag.
     *
     * @param version entity version
     * @return a strong entity tag, e.g. {@code "3"} (with the quotes, as HTTP requires)
     */
    public static String of(Long version) {
        return "\"" + version + "\"";
    }

    /**
     * Parses an {@code If-Match} header.
     *
     * @param header header value, e.g. {@code "3"} or {@code W/"3"}; {@code null} or {@code *} means "any"
     * @return the version, or {@code null} when there is no precondition
     * @throws PreconditionFailedException if the value is not a version this API issued
     */
    public static Long parseIfMatch(String header) {
        if (header == null || header.isBlank() || "*".equals(header.trim())) {
            return null;
        }
        String value = header.trim();
        if (value.startsWith("W/")) {
            value = value.substring(2);
        }
        value = value.replace("\"", "");
        try {
            return Long.valueOf(value);
        } catch (NumberFormatException e) {
            throw new PreconditionFailedException("If-Match must be an ETag returned by this API, e.g. \"0\"");
        }
    }

    /**
     * Checks whether an {@code If-None-Match} header already names the current version.
     *
     * @param ifNoneMatch {@code If-None-Match} header value, may be {@code null}
     * @param version     current entity version
     * @return {@code true} if the client already has this version (answer 304)
     */
    public static boolean matches(String ifNoneMatch, Long version) {
        if (ifNoneMatch == null) {
            return false;
        }
        String current = of(version);
        for (String tag : ifNoneMatch.split(",")) {
            String t = tag.trim();
            if (t.startsWith("W/")) {
                t = t.substring(2);
            }
            if (t.equals(current) || "*".equals(t)) {
                return true;
            }
        }
        return false;
    }
}
