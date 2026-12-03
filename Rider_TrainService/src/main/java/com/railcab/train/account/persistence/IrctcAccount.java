package com.railcab.train.account.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.OffsetDateTime;

/**
 * An IRCTC login linked to a user (table {@code irctc_accounts}). An IRCTC login can be linked once
 * per user (unique {@code (user_id, irctc_user_login)}); a soft-deleted row is re-activated rather
 * than duplicated. The migration additionally ensures one non-deleted account per IRCTC login
 * globally (partial unique index on {@code lower(irctc_user_login)}).
 */
@Entity
@Table(name = "irctc_accounts", uniqueConstraints =
        @UniqueConstraint(name = "uk_irctc_accounts_user_login", columnNames = {"user_id", "irctc_user_login"}))
@Getter
@Setter
public class IrctcAccount {

    /** Internal surrogate key. */
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Organization the record belongs to; null for records stored before organizations (V7 migration). */
    @Column(name = "tenant_id", length = 64)
    private String tenantId;

    /** UAM user id of the owner. */
    @Column(name = "user_id", nullable = false, length = 64)
    private String userId;

    @Column(name = "irctc_user_login", nullable = false, length = 100)
    private String irctcUserLogin;

    @Column(name = "is_primary", nullable = false)
    private Boolean isPrimary = false;

    /** ACTIVE or DELETED (soft delete); other values are possible. */
    @Column(name = "status", nullable = false, length = 20)
    private String status = "ACTIVE";

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;

    /** UAM id of the actor that created the row. */
    @Column(name = "created_by", length = 64)
    private String createdBy;

    /** UAM id of the actor that last changed the row. */
    @Column(name = "updated_by", length = 64)
    private String updatedBy;
}
