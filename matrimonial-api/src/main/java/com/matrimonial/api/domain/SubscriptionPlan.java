package com.matrimonial.api.domain;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.Instant;

/** Ops-managed, soft-toggled like PlatformConfigOption - deactivating a plan hides it from new purchases without disturbing existing Subscriptions already on it. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SubscriptionPlan {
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

    /** The organization that created the plan; null for a shared plan every organization can see (but only the platform organization changes). */
    private String tenantId;

    /** The level this plan belongs to; null for a plan created before tiers existed. */
    private DomainEnums.PlanTier tier;

    /** One line a customer reads under the plan name, e.g. "Best for serious seekers". */
    private String tagline;

    /** Extra benefits shown as plain lines, on top of the ones the entitlements below describe. */
    private java.util.List<String> benefits;

    /** Contact reveals included while the plan runs: -1 unlimited, 0 none (reveals are then paid from the wallet), n a cap. */
    private int contactViews;

    /** True when the member sends interests without the daily free limit or a per-send charge. */
    private boolean unlimitedInterests;

    /** True when the advanced search filters are open to the member. */
    private boolean premiumSearchFilters;

    /** True when the member's profile is listed ahead of others in search results. */
    private boolean profileHighlight;

    /** True when Ops assigns a relationship manager to the plan's members (informational: assigned by hand). */
    private boolean relationshipManager;

    /** Shown with a "Recommended" badge. */
    private boolean recommended;

    /** Lowest first; ties fall back to the price. */
    private int sortOrder;

    /** The price before a discount, shown struck through next to the price; null when there is no discount. */
    private BigDecimal listPrice;

    @NotNull
    private Instant createdAt;
}
