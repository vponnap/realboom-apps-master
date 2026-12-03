package com.railcab.config.content.banner;

import com.railcab.config.content.ContentConstants;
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

/** A promotional banner shown in the apps (table {@code config_banner}). */
@Entity
@Table(name = "config_banner")
@Getter
@Setter
public class ConfigBanner {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Organization that owns this row; null = shared by every organization (V3 migration). */
    @Column(name = "tenant_id", length = 64)
    private String tenantId;

    @Column(name = "title", nullable = false, length = 200)
    private String title;

    @Column(name = "image_url", nullable = false, length = 500)
    private String imageUrl;

    @Column(name = "link_url", length = 500)
    private String linkUrl;

    /** ALL, CUSTOMER, DRIVER, ... */
    @Column(name = "audience", nullable = false, length = 20)
    private String audience = ContentConstants.AUDIENCE_ALL;

    /** Null means every city. */
    @Column(name = "city_code", length = 20)
    private String cityCode;

    /** Null means every language. */
    @Column(name = "language", length = 10)
    private String language;

    @Column(name = "starts_at")
    private Instant startsAt;

    @Column(name = "ends_at")
    private Instant endsAt;

    @Column(name = "display_order", nullable = false)
    private int displayOrder;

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
