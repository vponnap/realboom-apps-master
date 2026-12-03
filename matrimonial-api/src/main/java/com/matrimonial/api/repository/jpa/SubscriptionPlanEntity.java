package com.matrimonial.api.repository.jpa;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Table(name = "subscription_plans")
public class SubscriptionPlanEntity {

    @Id
    private String id;

    @Column(nullable = false)
    @NotBlank
    private String name;

    @Positive
    private int durationDays;

    @Column(nullable = false, precision = 15, scale = 2)
    @NotNull
    private BigDecimal price;

    @Column(nullable = false)
    @NotBlank
    private String currency;

    private boolean active;

    @Column(length = 64)
    private String tenantId;

    @Column(length = 16)
    private String tier;

    @Column(length = 160)
    private String tagline;

    /** Benefit lines, one per line of text. */
    @Column(columnDefinition = "text")
    private String benefits;

    private Integer contactViews;

    private Boolean unlimitedInterests;

    private Boolean premiumSearchFilters;

    private Boolean profileHighlight;

    private Boolean relationshipManager;

    private Boolean recommended;

    private Integer sortOrder;

    @Column(precision = 15, scale = 2)
    private BigDecimal listPrice;

    @NotNull
    private Instant createdAt;

    @PrePersist
    void ensureId() {
        if (id == null) {
            id = UUID.randomUUID().toString();
        }
    }
}
