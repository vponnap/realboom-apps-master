package com.matrimonial.api.dto;


import com.matrimonial.api.util.Money;
import lombok.Builder;
import lombok.Data;

import java.util.List;

/** A plan as Ops and customers read it: what it costs, how long it runs, and what it includes. */
@Data
@Builder
public class SubscriptionPlanResponse {
    private String id;
    private String name;
    private int durationDays;
    private Money price;
    private boolean active;
    private String tier;
    private String tagline;
    private List<String> benefits;
    /** -1 unlimited, 0 none, n a cap. */
    private int contactViews;
    private boolean unlimitedInterests;
    private boolean premiumSearchFilters;
    private boolean profileHighlight;
    private boolean relationshipManager;
    private boolean recommended;
    private int sortOrder;
    private Money listPrice;
    /** Whole-percent saving against the list price; null when there is no discount. */
    private Integer discountPercent;
    /** True for a plan every organization sees (it has no owner organization). */
    private boolean shared;
    /** True when the signed-in caller may change the plan. */
    private boolean editable;
}
