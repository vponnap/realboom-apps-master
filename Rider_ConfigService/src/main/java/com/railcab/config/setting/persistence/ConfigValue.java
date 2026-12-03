package com.railcab.config.setting.persistence;

import java.time.Instant;

import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import com.railcab.config.setting.model.ChangeAction;
import com.railcab.config.setting.model.ScopeType;
import com.railcab.config.setting.model.ValueStatus;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

/**
 * Current value of one setting in one scope (table {@code config_value}), unique on
 * (key, scopeType, scopeId) among the shared rows ({@code tenantId} null) and per organization (V3 migration). {@code scopeId} is the empty string for GLOBAL and the city code for CITY.
 *
 * <p>{@code status=ACTIVE}: {@link #value} is in force. {@code status=SCHEDULED}: nothing is in force yet
 * ({@code value} is null); only the pending change exists. A future-dated change on a row that already has an
 * ACTIVE value lives in the {@code pending*} fields until the activation job applies it.
 */
@Entity
@Table(name = "config_value")
@Getter
@Setter
public class ConfigValue {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "setting_key", nullable = false, length = 150)
    private String settingKey;

    @Enumerated(EnumType.STRING)
    @Column(name = "scope_type", nullable = false, length = 10)
    private ScopeType scopeType;

    /** Empty for GLOBAL; the upper-case city code for CITY. */
    @Column(name = "scope_id", nullable = false, length = 40)
    private String scopeId = "";

    /** Organization that owns this value; null = shared by every organization. */
    @Column(name = "tenant_id", length = 64)
    private String tenantId;

    @Column(name = "value", columnDefinition = "text")
    private String value;

    /** Global change counter value at which the active value was set (0 when nothing was ever active). */
    @Column(name = "version", nullable = false)
    private long version;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 12)
    private ValueStatus status = ValueStatus.ACTIVE;

    @Column(name = "effective_from")
    private Instant effectiveFrom;

    @Column(name = "set_by", length = 64)
    private String setBy;

    @Column(name = "reason", length = 500)
    private String reason;

    @Enumerated(EnumType.STRING)
    @Column(name = "pending_action", length = 20)
    private ChangeAction pendingAction;

    /** New value of the pending change; null for a pending REMOVE. */
    @Column(name = "pending_value", columnDefinition = "text")
    private String pendingValue;

    @Column(name = "pending_effective_from")
    private Instant pendingEffectiveFrom;

    @Column(name = "pending_reason", length = 500)
    private String pendingReason;

    @Column(name = "pending_maker", length = 64)
    private String pendingMaker;

    @Column(name = "pending_checker", length = 64)
    private String pendingChecker;

    @Column(name = "pending_change_request_id", length = 64)
    private String pendingChangeRequestId;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    /** True when this row has a value in force. */
    public boolean isInForce() {
        return status == ValueStatus.ACTIVE && value != null;
    }

    /** True when a future change is waiting on this row. */
    public boolean hasPending() {
        return pendingEffectiveFrom != null;
    }

    /** Forgets the pending change. */
    public void clearPending() {
        pendingAction = null;
        pendingValue = null;
        pendingEffectiveFrom = null;
        pendingReason = null;
        pendingMaker = null;
        pendingChecker = null;
        pendingChangeRequestId = null;
    }
}
