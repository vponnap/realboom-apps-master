package com.railcab.franchise.adapter.in.web;


import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.railcab.franchise.common.money.Money;
import com.railcab.franchise.common.money.NonNegativeMoney;
import com.railcab.franchise.common.money.PositiveMoney;
import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Request payloads (carried inside the standard CommonRequestObject envelope) of the commercial-model API. Enumerations travel as text
 * so a typo is answered with a field error instead of a parser message; days travel as {@code yyyy-MM-dd} text. Whether the values
 * make sense together (a fixed fee has no basis points, lines add up, ...) is checked by the domain and answered as 400. Every amount
 * is {@code {code, value}}: a rule that names a {@code currency} takes amounts in it only, and commission and referral plans take
 * amounts in the deployment currency ({@code franchise.currency}); any other currency is answered as 400.
 */
public final class CoreRequests {

    /** Day format of every date field. */
    public static final String DAY = "^\\d{4}-\\d{2}-\\d{2}$";
    private static final String DAY_MESSAGE = "must be a day written yyyy-MM-dd";

    private CoreRequests() {
    }

    /** A fee: fixed amount or basis points of a base, optional range (percentage only) and GST treatment. */
    public record FeeTermsRequest(
            @NotBlank @Pattern(regexp = "(?i)FIXED|PERCENTAGE", message = "must be FIXED or PERCENTAGE") String feeType,
            @NonNegativeMoney Money fixedAmount,
            @Min(1) @Max(10000) Integer percentageBp,
            @Size(max = 40) String percentageBase,
            @NonNegativeMoney Money minAmount,
            @NonNegativeMoney Money maxAmount,
            @Pattern(regexp = "(?i)INCLUSIVE|EXCLUSIVE|NOT_APPLICABLE", message = "must be INCLUSIVE, EXCLUSIVE or NOT_APPLICABLE") String gstTreatment,
            @Min(1) @Max(10000) Integer gstRateBp) {
    }

    /**
     * A fee schedule row. {@code version} is required when changing a row. A PLAN row is a named fee plan: {@code planCode} picks an
     * existing one, else {@code planName} names a new one (its code is made from the name); both are ignored for every other level.
     */
    public record FeeScheduleRequest(
            @NotBlank @Pattern(regexp = "(?i)FRANCHISE|PLAN|CITY_VERTICAL|VERTICAL|PLATFORM", message = "must be FRANCHISE, PLAN, CITY_VERTICAL, VERTICAL or PLATFORM") String scopeLevel,
            @Size(max = 64) String franchiseId,
            @Size(max = 20) String cityCode,
            @Size(max = 100) String vertical,
            @Size(max = 60) String planCode,
            @Size(max = 120) String planName,
            @NotNull @Valid FeeTermsRequest terms,
            @Pattern(regexp = "^([A-Za-z]{3})?$", message = "must be a three-letter ISO currency code") String currency,
            @Min(1) Integer maxAgents,
            @Min(1) Integer maxMembers,
            @NotBlank @Pattern(regexp = DAY, message = DAY_MESSAGE) String effectiveFrom,
            @Pattern(regexp = "^(\\d{4}-\\d{2}-\\d{2})?$", message = DAY_MESSAGE) String effectiveTo,
            @Min(0) Long version) {
    }

    /** One line of a commission plan. */
    public record PlanLineRequest(
            @NotBlank @Size(max = 30) String party,
            @Pattern(regexp = "(?i)FIXED|PERCENTAGE", message = "must be FIXED or PERCENTAGE") String valueType,
            @Min(0) @Max(10000) Integer basisPoints,
            @NonNegativeMoney Money fixedAmount,
            @NonNegativeMoney Money minAmount,
            @NonNegativeMoney Money maxAmount,
            Boolean active) {
    }

    /**
 * A commission plan (a new plan is the next version of its scope). {@code version} is required when changing a plan. {@code placeType}
 * (and optionally {@code countryCode}) are for the PLACE_TYPE_VERTICAL scope only. {@code eventType} is required for EVENT_TYPE_VERTICAL and
 * optional for FRANCHISE (with a vertical), PLAN, CITY_VERTICAL and PLACE_TYPE_VERTICAL, where it makes the plan apply to that event only
 * (it then wins over the same scope's plan without an event type); it is refused for VERTICAL and PLATFORM. A PLAN plan is a
 * named commission plan: {@code planCode} picks an existing one, else {@code planName} names a new one.
 */
    public record CommissionPlanRequest(
            @NotBlank @Pattern(regexp = "(?i)FRANCHISE|PLAN|CITY_VERTICAL|PLACE_TYPE_VERTICAL|EVENT_TYPE_VERTICAL|VERTICAL|PLATFORM", message = "must be FRANCHISE, PLAN, CITY_VERTICAL, PLACE_TYPE_VERTICAL, EVENT_TYPE_VERTICAL, VERTICAL or PLATFORM") String scopeLevel,
            @Size(max = 64) String franchiseId,
            @Size(max = 20) String cityCode,
            @Size(max = 100) String vertical,
            @Size(max = 60) String planCode,
            @Size(max = 120) String planName,
            @Pattern(regexp = WebConstants.LOCATION_TYPE_PATTERN, message = WebConstants.LOCATION_TYPE_MESSAGE) String placeType,
            @Pattern(regexp = "^([A-Za-z]{2})?$", message = "must be a two-letter country code") String countryCode,
            @Size(max = 60) String eventType,
            @NotBlank @Pattern(regexp = DAY, message = DAY_MESSAGE) String effectiveFrom,
            @Pattern(regexp = "^(\\d{4}-\\d{2}-\\d{2})?$", message = DAY_MESSAGE) String effectiveTo,
            @Pattern(regexp = "(?i)INCLUSIVE|EXCLUSIVE|NOT_APPLICABLE", message = "must be INCLUSIVE, EXCLUSIVE or NOT_APPLICABLE") String gstTreatment,
            @Min(1) @Max(10000) Integer gstRateBp,
            @Size(max = 20) String roundingMode,
            @Size(max = 30) String remainderParty,
            @Pattern(regexp = "(?i)ALWAYS|ACTIVE_DAY", message = "must be ALWAYS or ACTIVE_DAY") String cashbackCondition,
            @Size(max = 30) String unearnedCashbackParty,
            @Min(0) @Max(10000) Integer agentMinBp,
            @Min(0) @Max(10000) Integer agentMaxBp,
            @NotEmpty @Size(max = 20) List<@Valid PlanLineRequest> lines,
            @Min(0) Long version) {
    }

    /**
     * A referral plan. {@code version} is required when changing a plan. A PLAN plan is a named referral plan: {@code planCode} picks an
     * existing one, else {@code planName} names a new one.
     */
    public record ReferralPlanRequest(
            @NotBlank @Pattern(regexp = "(?i)FRANCHISE|PLAN|CITY_VERTICAL|VERTICAL|PLATFORM", message = "must be FRANCHISE, PLAN, CITY_VERTICAL, VERTICAL or PLATFORM") String scopeLevel,
            @Size(max = 64) String franchiseId,
            @Size(max = 20) String cityCode,
            @Size(max = 100) String vertical,
            @Size(max = 60) String planCode,
            @Size(max = 120) String planName,
            @NotBlank @Pattern(regexp = "(?i)FIXED|PERCENTAGE", message = "must be FIXED or PERCENTAGE") String valueType,
            @Min(0) @Max(10000) Integer basisPoints,
            @NonNegativeMoney Money fixedAmount,
            @NonNegativeMoney Money minAmount,
            @NonNegativeMoney Money maxAmount,
            @Min(1) Integer maxReferralsPerMember,
            @NotBlank @Pattern(regexp = DAY, message = DAY_MESSAGE) String effectiveFrom,
            @Pattern(regexp = "^(\\d{4}-\\d{2}-\\d{2})?$", message = DAY_MESSAGE) String effectiveTo,
            @Min(0) Long version) {
    }

    /** A payout rule: minimum payout and/or fee. {@code version} is required when changing a rule. */
    public record PayoutRuleRequest(
            @NotBlank @Pattern(regexp = "(?i)FRANCHISE|CITY_VERTICAL|VERTICAL|PLATFORM", message = "must be FRANCHISE, CITY_VERTICAL, VERTICAL or PLATFORM") String scopeLevel,
            @Size(max = 64) String franchiseId,
            @Size(max = 20) String cityCode,
            @Size(max = 100) String vertical,
            @NonNegativeMoney Money minimumAmount,
            @Valid FeeTermsRequest fee,
            @Pattern(regexp = "^([A-Za-z]{3})?$", message = "must be a three-letter ISO currency code") String currency,
            @NotBlank @Pattern(regexp = DAY, message = DAY_MESSAGE) String effectiveFrom,
            @Pattern(regexp = "^(\\d{4}-\\d{2}-\\d{2})?$", message = DAY_MESSAGE) String effectiveTo,
            @Min(0) Long version) {
    }

    /**
     * A request to be paid, the amount with its currency, asked of the wallet. The person is the caller; it is never in the body. The
     * application is optional when the franchise has only one.
     */
    @JsonIgnoreProperties({"currency"}) // sent by callers not yet moved to stage 3; the amount carries its currency now
    public record PayoutRequestBody(
            @NotBlank @Size(max = 64) String franchiseId,
            @NotBlank @Size(max = 30) String party,
            @NotNull @PositiveMoney Money amount,
            @Size(max = 64) String appCode,
            @Size(max = 500) String note) {

        public PayoutRequestBody(String franchiseId, String party, Money amount) {
            this(franchiseId, party, amount, null, null);
        }
    }

    /** An approval or rejection. */
    public record PayoutDecisionRequest(
            @NotBlank @Pattern(regexp = "(?i)APPROVE|REJECT", message = "must be APPROVE or REJECT") String decision,
            @Size(max = 500) String note) {
    }
}
