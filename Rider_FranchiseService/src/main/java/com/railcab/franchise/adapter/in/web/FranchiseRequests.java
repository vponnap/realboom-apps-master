package com.railcab.franchise.adapter.in.web;




import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.railcab.franchise.common.money.NonNegativeMoney;
import com.railcab.franchise.common.money.Money;
import java.util.List;

import com.railcab.franchise.domain.FranchiseConstants;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Request payloads (carried inside the standard CommonRequestObject envelope) of the franchise API. */
public final class FranchiseRequests {
    private FranchiseRequests() {
    }

    /**
     * What the franchise takes for one application: its fee and its number of agent places, and optionally how its money rules are
     * chosen. {@code fee} is {@code {code, value}}; its code is the application's currency. With a {@code templateId}, a missing
     * {@code agentLimit} or {@code fee} (and so the currency) is taken from the template.
     * Explicit {@code commission} and {@code referral} blocks win over the template, part by part; with none of them the platform's
     * own plan applies. Giving a commission or a referral (or a template that has one) needs the commission-plan (or referral-plan)
     * create privilege of the caller.
     */
    @JsonIgnoreProperties({"currency"}) // sent by callers not yet moved to stage 3; the amount carries its currency now
    public record ApplicationTermsRequest(
            @NotBlank @Size(max = 100) String applicationCode,
            @Min(1) @Max(FranchiseConstants.MAX_AGENT_LIMIT) Integer agentLimit,
            @NonNegativeMoney Money fee,
            @Size(max = 64) String templateId,
            @Valid PackageRequests.CommissionBlockRequest commission,
            @Valid PackageRequests.ReferralBlockRequest referral,
            @Size(max = 64) String locationId) {
    }

    /** Opens a franchise: give {@code ownerUserId} for an existing owner, or {@code ownerEmail} and {@code ownerName} for a new one. */
    public record CreateFranchiseRequest(
            @NotEmpty @Size(max = FranchiseConstants.MAX_APPLICATIONS) List<@Valid ApplicationTermsRequest> applications,
            @Size(max = 64) String ownerUserId,
            @Email @Size(max = 200) String ownerEmail,
            @Size(max = 200) String ownerName,
            @Size(max = 50) String ownerPhone) {
    }

    /**
     * A franchise plan: places and fee for an application. Give {@code locationId} for the plan of one place, or {@code scopeType}
     * with {@code scopeLocationId} (or {@code countryCode}) for a type default; only a country is the country's plan, and nothing is
     * the application's general plan. {@code stateCode}, {@code stateName}, {@code city} and {@code districtCode} are the first
     * release's area text: deprecated, still accepted when no locationId or scopeType is given. {@code fee} is {@code {code, value}}
     * and its code is the plan's currency.
     */
    @JsonIgnoreProperties({"currency"}) // sent by callers not yet moved to stage 3; the amount carries its currency now
    public record PlanRequest(
            @NotBlank @Size(max = 100) String applicationCode,
            @Pattern(regexp = "^([A-Za-z]{2})?$", message = "must be a two-letter ISO country code") String countryCode,
            @Size(max = FranchiseConstants.MAX_PLAN_TEXT_LENGTH) String countryName,
            @Size(max = FranchiseConstants.MAX_STATE_CODE_LENGTH) String stateCode,
            @Size(max = FranchiseConstants.MAX_PLAN_TEXT_LENGTH) String stateName,
            @Size(max = FranchiseConstants.MAX_PLAN_TEXT_LENGTH) String city,
            @Size(max = FranchiseConstants.MAX_DISTRICT_CODE_LENGTH) String districtCode,
            @NotNull @Min(1) @Max(FranchiseConstants.MAX_AGENT_LIMIT) Integer agentLimit,
            @NotNull @NonNegativeMoney Money fee,
            @Size(max = 64) String locationId,
            @Size(max = 20) String scopeType,
            @Size(max = 64) String scopeLocationId) {
    }

    /** New agent places and fee of an application the franchise already has; the fee must be in the application's currency. */
    public record UpdateApplicationRequest(
            @NotNull @Min(1) @Max(FranchiseConstants.MAX_AGENT_LIMIT) Integer agentLimit,
            @NotNull @NonNegativeMoney Money fee,
            @Size(max = 64) String locationId) {
    }

    /** The status an administrator sets on a franchise: ACTIVE, SUSPENDED or CLOSED, in any case. */
    public record FranchiseStatusRequest(
            @NotBlank @Pattern(regexp = "(?i)ACTIVE|SUSPENDED|CLOSED", message = "must be ACTIVE, SUSPENDED or CLOSED") String status) {
    }

    /** The franchise to put a franchise under; blank puts it at the top. */
    public record FranchiseParentRequest(@Size(max = 64) String parentFranchiseId) {
    }

    /** An owner's request for more agent places in one application. */
    public record MoreAgentsRequestBody(
            @NotNull @Min(1) @Max(FranchiseConstants.MAX_AGENT_LIMIT) Integer agents,
            @Size(max = 500) String note) {
    }

    /**
     * A new agent. The agent always gets the fixed agent role of the application.
     *
     * @param roleCode deprecated and ignored: kept for one release so older clients that still send it keep working
     */
    public record AddAgentRequest(
            @Size(max = 100) String roleCode,
            @NotBlank @Size(max = 100) String applicationCode,
            @NotBlank @Size(max = 200) String fullName,
            @NotBlank @Email @Size(max = 200) String email,
            @Size(max = 50) String phone) {
    }
}
