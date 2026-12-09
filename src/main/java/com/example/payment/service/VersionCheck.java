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

import com.example.payment.entity.AuditableEntity;
import com.example.payment.exception.PreconditionFailedException;

/**
 * Optimistic locking over HTTP: compares the version a client sent in {@code If-Match} with the entity's
 * current {@code @Version}.
 */
final class VersionCheck {

    private VersionCheck() {
    }

    /**
     * Fails if the client's version is stale.
     *
     * @param expected version from {@code If-Match}, or {@code null} for "no precondition"
     * @param entity   current entity
     * @throws PreconditionFailedException if the versions differ
     */
    static void check(Long expected, AuditableEntity entity) {
        if (expected != null && !expected.equals(entity.getVersion())) {
            throw new PreconditionFailedException("Resource has changed: If-Match \"" + expected
                    + "\" does not match the current ETag \"" + entity.getVersion() + "\"");
        }
    }
}
