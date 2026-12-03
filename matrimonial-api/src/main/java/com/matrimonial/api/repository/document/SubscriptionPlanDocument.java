package com.matrimonial.api.repository.document;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

import java.math.BigDecimal;
import java.time.Instant;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Document(collection = "subscription_plans")
public class SubscriptionPlanDocument {
    @Id
    private String id;

    @NotBlank
    private String name;

    @Positive
    private int durationDays;

    @NotNull
    private BigDecimal price;

    @NotBlank
    private String currency;

    private boolean active;

    private String tenantId;

    private String tier;

    private String tagline;

    private java.util.List<String> benefits;

    private Integer contactViews;

    private Boolean unlimitedInterests;

    private Boolean premiumSearchFilters;

    private Boolean profileHighlight;

    private Boolean relationshipManager;

    private Boolean recommended;

    private Integer sortOrder;

    private BigDecimal listPrice;

    @NotNull
    private Instant createdAt;
}
