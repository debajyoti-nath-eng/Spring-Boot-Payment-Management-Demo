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
 * Life-cycle status of a {@link Customer}. Stored as text ({@code @Enumerated(EnumType.STRING)}), so
 * re-ordering the constants never corrupts existing rows.
 */
public enum CustomerStatus {
    /** May create payments. */
    ACTIVE,
    /** Temporarily blocked: new authorizations are declined. */
    SUSPENDED,
    /** Account closed: kept for history only. */
    CLOSED
}
