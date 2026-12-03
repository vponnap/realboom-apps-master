package com.matrimonial.api.dto;


import com.matrimonial.api.util.Money;
import com.matrimonial.api.util.MoneyBounds;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;

/**
 * A plan Ops creates or edits (the same body for both). Ops-only, English-only validation messages - same deliberate scope
 * boundary as CreatePlatformConfigOptionRequest. The entitlement fields are optional: left out, a plan grants what every
 * subscription always did (unlimited interests, free contact reveals, the advanced filters).
 */
@Data
public class CreateSubscriptionPlanRequest {

    @NotBlank(message = "name is required")
    @Size(max = 80, message = "name must be at most 80 characters")
    private String name;

    @Positive(message = "durationDays must be positive")
    private int durationDays;

    /** Price {code, value}; the currency is inside (the separate currency field is gone). */
    @NotNull(message = "price is required")
    @MoneyBounds(min = "0.01", message = "price must be greater than zero")
    private Money price;

    @Pattern(regexp = "SILVER|GOLD|PLATINUM", message = "tier must be SILVER, GOLD or PLATINUM")
    private String tier;

    @Size(max = 160, message = "tagline must be at most 160 characters")
    private String tagline;

    @Size(max = 12, message = "at most 12 benefit lines")
    private List<@NotBlank @Size(max = 120, message = "a benefit line must be at most 120 characters") String> benefits;

    /** -1 unlimited, 0 none, n a cap per subscription. */
    @Min(value = -1, message = "contactViews must be -1 (unlimited), 0 or more")
    private Integer contactViews;

    private Boolean unlimitedInterests;

    private Boolean premiumSearchFilters;

    private Boolean profileHighlight;

    private Boolean relationshipManager;

    private Boolean recommended;

    @Min(value = 0, message = "sortOrder must be 0 or more")
    private Integer sortOrder;

    @MoneyBounds(min = "0.01", message = "listPrice must be greater than zero")
    private Money listPrice;

    /** Whether the plan is on sale; only meaningful when editing (a new plan is always active). */
    private Boolean active;

    @AssertTrue(message = "listPrice must be in the same currency as price")
    public boolean isListPriceInPriceCurrency() {
        return listPrice == null || price == null || listPrice.code().equals(price.code());
    }

    @AssertTrue(message = "listPrice must be higher than price (it is the price before the discount)")
    public boolean isListPriceAbovePrice() {
        return listPrice == null || price == null || listPrice.value().compareTo(price.value()) > 0;
    }
}
