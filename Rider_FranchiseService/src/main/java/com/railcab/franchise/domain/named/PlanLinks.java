package com.railcab.franchise.domain.named;

import java.util.Locale;

/** The named plans an application of a franchise follows, by kind; a blank code means none (the rules that apply). */
public record PlanLinks(String feePlanCode, String commissionPlanCode, String referralPlanCode) {

    public static final PlanLinks NONE = new PlanLinks(null, null, null);

    public PlanLinks {
        feePlanCode = normal(feePlanCode);
        commissionPlanCode = normal(commissionPlanCode);
        referralPlanCode = normal(referralPlanCode);
    }

    public boolean isEmpty() {
        return feePlanCode == null && commissionPlanCode == null && referralPlanCode == null;
    }

    /** The code linked for {@code kind}, or null. */
    public String code(NamedPlanKind kind) {
        return switch (kind) {
            case FEE_SCHEDULE -> feePlanCode;
            case COMMISSION_PLAN -> commissionPlanCode;
            case REFERRAL_PLAN -> referralPlanCode;
        };
    }

    private static String normal(String code) {
        return code == null || code.isBlank() ? null : code.trim().toUpperCase(Locale.ROOT);
    }
}
