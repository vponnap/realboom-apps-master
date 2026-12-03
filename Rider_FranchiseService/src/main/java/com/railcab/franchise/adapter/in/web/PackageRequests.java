package com.railcab.franchise.adapter.in.web;

import com.railcab.franchise.common.money.Money;
import com.railcab.franchise.common.money.MoneyDefaults;
import com.railcab.franchise.common.money.NonNegativeMoney;
import java.util.List;

import com.railcab.franchise.adapter.in.web.CoreRequests.FeeTermsRequest;
import com.railcab.franchise.adapter.in.web.CoreRequests.PlanLineRequest;
import com.railcab.franchise.application.PackageTemplateUseCase;
import com.railcab.franchise.domain.EnumParser;
import com.railcab.franchise.domain.FranchiseModels.PackageChoice;
import com.railcab.franchise.domain.commission.CommissionPlan.PlanLine;
import com.railcab.franchise.domain.commission.ReferralRate;
import com.railcab.franchise.domain.fee.FeeValueType;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Request payloads (inside the standard CommonRequestObject envelope) of the package templates and of the money-rule blocks an
 * application may carry when a franchise takes it. Enumerations travel as text; whether the values make sense together (lines add
 * up, a fixed value has no basis points, ...) is checked by the domain and answered as 400.
 */
public final class PackageRequests {

    private PackageRequests() {
    }

    /** The commission lines of a franchise's own plan; checked exactly like the lines of a commission plan (OWNER is the remainder). */
    public record CommissionBlockRequest(@NotNull @Size(min = 1, max = 20) List<@Valid PlanLineRequest> lines) {
    }

    /** What a referrer earns: basis points (PERCENTAGE) or a fixed amount (FIXED), optionally inside a range (percentage only). */
    public record ReferralBlockRequest(
            @NotBlank @Pattern(regexp = "(?i)FIXED|PERCENTAGE", message = "must be FIXED or PERCENTAGE") String valueType,
            @Min(0) @Max(10000) Integer basisPoints,
            @NonNegativeMoney Money fixedAmount,
            @NonNegativeMoney Money minAmount,
            @NonNegativeMoney Money maxAmount,
            @Min(1) Integer maxReferralsPerMember) {
    }

    /**
     * A package template: the named plans it picks (codes of a fee plan, a commission plan and a referral plan of the same application;
     * blank: the rules that apply). The agent places come from the fee plan. {@code version} is required when changing one; {@code active} switches it on or
     * off (a new one starts active).
     */
    public record PackageTemplateRequest(
            @NotBlank @Size(max = 120) String name,
            @NotBlank @Size(max = 100) String applicationCode,
            @Size(max = 500) String description,
            @Size(max = 30) String placeType,
            @Size(max = 60) String feePlanCode,
            @Size(max = 60) String commissionPlanCode,
            @Size(max = 60) String referralPlanCode,
            Boolean active,
            @Min(0) Long version) {
    }

    /** The domain command of a template request. */
    static PackageTemplateUseCase.Command command(PackageTemplateRequest r) {
        return new PackageTemplateUseCase.Command(r.name(), r.applicationCode(), r.description(), r.placeType(),
                r.feePlanCode(), r.commissionPlanCode(), r.referralPlanCode(), r.active(), r.version());
    }

    /** The choice an application carries, or null when it carries none. */
    static PackageChoice choice(String templateId, CommissionBlockRequest commission, ReferralBlockRequest referral) {
        String template = templateId == null || templateId.isBlank() ? null : templateId.trim();
        // A franchise's own plan keeps its amounts in the deployment currency, as every commission and referral plan does.
        List<PlanLine> lines = commission == null ? List.of() : CoreWebMapper.lines(commission.lines(), MoneyDefaults.currency());
        if (template == null && lines.isEmpty() && referral == null) {
            return null;
        }
        return new PackageChoice(template, lines, referral(referral, MoneyDefaults.currency()), referral == null ? null : referral.maxReferralsPerMember());
    }

    /** The referral rate of a block whose amounts must be in {@code currency} (null: any). */
    static ReferralRate referral(ReferralBlockRequest r, String currency) {
        if (r == null) {
            return null;
        }
        return new ReferralRate(EnumParser.parse(FeeValueType.class, r.valueType(), "valueType"), r.basisPoints() == null ? 0 : r.basisPoints(),
                WebMoney.valueIn(r.fixedAmount(), currency, "referral.fixedAmount"), WebMoney.valueIn(r.minAmount(), currency, "referral.minAmount"),
                WebMoney.valueIn(r.maxAmount(), currency, "referral.maxAmount"));
    }
}
