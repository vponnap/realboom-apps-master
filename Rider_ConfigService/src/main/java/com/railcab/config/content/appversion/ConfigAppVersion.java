package com.railcab.config.content.appversion;

import java.time.Instant;

import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

/** Minimum / latest app version for one app and platform (table {@code config_app_version}). */
@Entity
@Table(name = "config_app_version")
@Getter
@Setter
public class ConfigAppVersion {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Organization that owns this row; null = shared by every organization (V3 migration). */
    @Column(name = "tenant_id", length = 64)
    private String tenantId;

    /** CUSTOMER, DRIVER, ... (upper case). */
    @Column(name = "app", nullable = false, length = 30)
    private String app;

    /** ANDROID or IOS (upper case). */
    @Column(name = "platform", nullable = false, length = 20)
    private String platform;

    @Column(name = "min_version", nullable = false, length = 30)
    private String minVersion;

    @Column(name = "latest_version", nullable = false, length = 30)
    private String latestVersion;

    @Column(name = "force_update", nullable = false)
    private boolean forceUpdate;

    @Column(name = "message", length = 500)
    private String message;

    /** Null means every city. */
    @Column(name = "city_code", length = 20)
    private String cityCode;

    @Column(name = "active", nullable = false)
    private boolean active = true;

    @Column(name = "created_by", length = 64)
    private String createdBy;

    @Column(name = "updated_by", length = 64)
    private String updatedBy;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;
}
