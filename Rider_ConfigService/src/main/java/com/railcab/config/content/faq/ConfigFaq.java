package com.railcab.config.content.faq;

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

/** A frequently asked question (table {@code config_faq}). */
@Entity
@Table(name = "config_faq")
@Getter
@Setter
public class ConfigFaq {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Organization that owns this row; null = shared by every organization (V3 migration). */
    @Column(name = "tenant_id", length = 64)
    private String tenantId;

    @Column(name = "question", nullable = false, length = 500)
    private String question;

    @Column(name = "answer", nullable = false, columnDefinition = "text")
    private String answer;

    @Column(name = "audience", nullable = false, length = 20)
    private String audience = ContentConstants.AUDIENCE_ALL;

    @Column(name = "language", nullable = false, length = 10)
    private String language = ContentConstants.DEFAULT_LANGUAGE;

    /** Null means every city. */
    @Column(name = "city_code", length = 20)
    private String cityCode;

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
