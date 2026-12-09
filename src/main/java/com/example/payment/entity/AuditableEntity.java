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

import jakarta.persistence.Column;
import jakarta.persistence.EntityListeners;
import jakarta.persistence.MappedSuperclass;
import jakarta.persistence.Version;
import java.time.Instant;
import org.springframework.data.annotation.CreatedBy;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.LastModifiedBy;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

/**
 * Base class for every mutable entity: audit columns plus an optimistic-locking version.
 *
 * <p><b>JPA feature: {@code @MappedSuperclass}.</b> The fields below become columns of each subclass's
 * table; there is no table for this class itself.</p>
 *
 * <p><b>Spring Data feature: auditing.</b> {@link AuditingEntityListener} fills {@code createdAt},
 * {@code updatedAt}, {@code createdBy} and {@code lastModifiedBy} on insert and update (enabled by
 * {@code @EnableJpaAuditing} in {@code JpaConfig}).</p>
 *
 * <p><b>JPA feature: {@code @Version} (optimistic locking).</b> Hibernate adds
 * {@code WHERE version = ?} to every UPDATE and increments the value. If another transaction changed the
 * row in between, no row matches and Hibernate throws an {@code OptimisticLockException}, which the API
 * reports as 409. The same number is exposed over HTTP as the {@code ETag}.</p>
 */
@MappedSuperclass
@EntityListeners(AuditingEntityListener.class)
public abstract class AuditableEntity {

    /** Creates the auditable base; called by the JPA provider and subclasses. */
    protected AuditableEntity() {
        // no state to initialise
    }

    @Version
    @Column(nullable = false)
    private Long version;

    @CreatedDate
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @LastModifiedDate
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @CreatedBy
    @Column(name = "created_by", length = 64, updatable = false)
    private String createdBy;

    @LastModifiedBy
    @Column(name = "last_modified_by", length = 64)
    private String lastModifiedBy;

    /**
     * Optimistic-locking version, also used as the HTTP ETag.
     *
     * @return the version ({@code null} before the first insert)
     */
    public Long getVersion() {
        return version;
    }

    /**
     * When the row was inserted (UTC).
     *
     * @return creation timestamp
     */
    public Instant getCreatedAt() {
        return createdAt;
    }

    /**
     * When the row was last updated (UTC).
     *
     * @return last-modified timestamp
     */
    public Instant getUpdatedAt() {
        return updatedAt;
    }

    /**
     * Who inserted the row ({@code X-Operator-Id} header or {@code system}).
     *
     * @return creating operator
     */
    public String getCreatedBy() {
        return createdBy;
    }

    /**
     * Who last updated the row.
     *
     * @return last modifying operator
     */
    public String getLastModifiedBy() {
        return lastModifiedBy;
    }
}
