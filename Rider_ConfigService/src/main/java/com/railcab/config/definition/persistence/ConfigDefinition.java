package com.railcab.config.definition.persistence;

import java.time.Instant;

import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import com.railcab.config.definition.model.Risk;
import com.railcab.config.definition.model.ValueType;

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
 * Definition of one managed setting (table {@code config_definition}). Rows are upserted from the catalog file at
 * startup; nothing edits them at runtime. A key removed from the catalog is marked inactive, never deleted.
 */
@Entity
@Table(name = "config_definition", uniqueConstraints =
        @UniqueConstraint(name = "uk_config_definition_key", columnNames = "setting_key"))
@Getter
@Setter
public class ConfigDefinition {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Unique key, e.g. {@code dispatch.offerTtlSeconds}. */
    @Column(name = "setting_key", nullable = false, length = 150)
    private String settingKey;

    @Enumerated(EnumType.STRING)
    @Column(name = "value_type", nullable = false, length = 20)
    private ValueType valueType;

    @Column(name = "default_value", columnDefinition = "text")
    private String defaultValue;

    /** Lower bound (numbers) or minimum length (STRING). */
    @Column(name = "min_value", length = 64)
    private String minValue;

    /** Upper bound (numbers) or maximum length (STRING). */
    @Column(name = "max_value", length = 64)
    private String maxValue;

    /** Comma separated allowed values of an ENUM. */
    @Column(name = "enum_values", columnDefinition = "text")
    private String enumValues;

    @Column(name = "unit", length = 30)
    private String unit;

    @Column(name = "category", nullable = false, length = 60)
    private String category;

    @Column(name = "description", columnDefinition = "text")
    private String description;

    @Enumerated(EnumType.STRING)
    @Column(name = "risk", nullable = false, length = 10)
    private Risk risk;

    @Column(name = "city_overridable", nullable = false)
    private boolean cityOverridable;

    /** Service that reads this setting. */
    @Column(name = "owner_service", length = 60)
    private String ownerService;

    /** Rollout wave of the catalog entry (documentation). */
    @Column(name = "wave")
    private Integer wave;

    /** Whether the owning service already reads the value live (documentation shown in the admin screen). */
    @Column(name = "consumer_readiness", length = 200)
    private String consumerReadiness;

    /** False when the default needs a business decision and must not be seeded as a stored value. */
    @Column(name = "seed_default", nullable = false)
    private boolean seedDefault = true;

    @Column(name = "active", nullable = false)
    private boolean active = true;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;
}
