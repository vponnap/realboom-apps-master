package com.matrimonial.api.repository.mapper;

import com.matrimonial.api.domain.DomainEnums;

import java.util.Arrays;
import java.util.List;

/**
 * What a plan stored before tiers existed grants: everything it used to (every active subscription meant unlimited interests,
 * free contact reveals and the advanced filters), so adding the new columns changes nothing for existing plans.
 */
public final class PlanEntitlementDefaults {

    public static final int UNLIMITED = -1;

    private PlanEntitlementDefaults() {
    }

    public static int contactViews(Integer stored) {
        return stored == null ? UNLIMITED : stored;
    }

    public static boolean flagDefaultingTrue(Boolean stored) {
        return stored == null || stored;
    }

    public static boolean flagDefaultingFalse(Boolean stored) {
        return stored != null && stored;
    }

    public static DomainEnums.PlanTier tier(String stored) {
        if (stored == null || stored.isBlank()) {
            return null;
        }
        try {
            return DomainEnums.PlanTier.valueOf(stored.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    public static String joinBenefits(List<String> benefits) {
        return benefits == null || benefits.isEmpty() ? null : String.join("\n", benefits);
    }

    public static List<String> splitBenefits(String stored) {
        return stored == null || stored.isBlank()
                ? List.of()
                : Arrays.stream(stored.split("\\R")).map(String::trim).filter(line -> !line.isEmpty()).toList();
    }
}
