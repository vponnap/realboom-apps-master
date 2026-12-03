package com.railcab.config.setting.persistence;

import java.time.Instant;

import com.railcab.config.setting.model.ChangeAction;
import com.railcab.config.setting.model.ScopeType;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Getter;
import lombok.Setter;

/**
 * One applied change (table {@code config_value_history}). {@code changeRequestId} is unique when present, which is
 * what makes the maker-checker apply callback idempotent.
 */
@Entity
@Table(name = "config_value_history", uniqueConstraints = {
        @UniqueConstraint(name = "uk_config_history_change_request", columnNames = "change_request_id"),
        @UniqueConstraint(name = "uk_config_history_version", columnNames = {"version", "setting_key", "scope_type", "scope_id"})})
@Getter
@Setter
public class ConfigValueHistory {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "setting_key", nullable = false, length = 150)
    private String settingKey;

    @Enumerated(EnumType.STRING)
    @Column(name = "scope_type", nullable = false, length = 10)
    private ScopeType scopeType;

    @Column(name = "scope_id", nullable = false, length = 40)
    private String scopeId = "";

    /** Organization the change belongs to; null = a change of the shared value. */
    @Column(name = "tenant_id", length = 64)
    private String tenantId;

    /** Global change counter value of this change. */
    @Column(name = "version", nullable = false)
    private long version;

    @Column(name = "old_value", columnDefinition = "text")
    private String oldValue;

    @Column(name = "new_value", columnDefinition = "text")
    private String newValue;

    @Enumerated(EnumType.STRING)
    @Column(name = "action", nullable = false, length = 24)
    private ChangeAction action;

    @Column(name = "reason", length = 500)
    private String reason;

    @Column(name = "maker", length = 64)
    private String maker;

    @Column(name = "checker", length = 64)
    private String checker;

    @Column(name = "change_request_id", length = 64)
    private String changeRequestId;

    @Column(name = "effective_from")
    private Instant effectiveFrom;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;
}
