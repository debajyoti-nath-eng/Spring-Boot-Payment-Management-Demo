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
 * Thrown for a request that is syntactically fine but semantically invalid, e.g. an unknown sort property
 * or a time range whose end is before its start.
 *
 * <p>Mapped by {@link GlobalExceptionHandler} to <b>400 Bad Request</b>.</p>
 */
public class InvalidRequestException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    /**
     * Creates the exception.
     *
     * @param message client-safe explanation
     */
    public InvalidRequestException(String message) {
        super(message);
    }
}
