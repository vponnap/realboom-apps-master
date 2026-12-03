package com.railcab.franchise.application;

import java.util.Currency;
import java.util.Locale;

import com.railcab.franchise.domain.FranchiseException;
import com.railcab.franchise.domain.FranchiseStore;
import com.railcab.franchise.domain.rule.RuleScope;
import com.railcab.franchise.domain.rule.ScopeLevel;

/** Checks the use cases share when they take the inputs of a money rule. */
final class RuleInputs {

    private RuleInputs() {
    }

    /** The upper-case ISO currency code of {@code value}, or {@code fallback} when it is blank.
     *
     * @throws FranchiseException (INVALID) when it names no real currency */
    static String currency(String value, String fallback) {
        if (value == null || value.isBlank()) {
            return fallback;
        }
        String code = value.trim().toUpperCase(Locale.ROOT);
        try {
            Currency.getInstance(code);
        } catch (IllegalArgumentException e) {
            throw FranchiseException.invalid("Unknown currency: " + value);
        }
        return code;
    }

    /**
     * A rule for a single franchise needs that franchise to exist in the organization.
     *
     * @throws FranchiseException (NOT_FOUND) when it does not
     */
    static void requireFranchise(FranchiseStore franchises, String tenantId, RuleScope scope) {
        if (scope.level() == ScopeLevel.FRANCHISE && franchises.find(tenantId, scope.franchiseId()).isEmpty()) {
            throw FranchiseException.notFound("Franchise not found: " + scope.franchiseId());
        }
    }

    /**
     * Only commission plans can be set per place type.
     *
     * @throws FranchiseException (INVALID) for a place-type scope on any other kind of rule
     */
    static void rejectPlaceTypeScope(RuleScope scope) {
        if (scope.level() == ScopeLevel.PLACE_TYPE_VERTICAL) {
            throw FranchiseException.invalid("Only commission plans can be set per place type");
        }
        if (scope.level() == ScopeLevel.EVENT_TYPE_VERTICAL || !scope.eventType().isEmpty()) {
            throw FranchiseException.invalid("Only commission plans can be set per event type");
        }
    }

    /**
     * Payout rules are never named plans.
     *
     * @throws FranchiseException (INVALID) for a PLAN scope on a payout rule
     */
    static void rejectPlanScope(RuleScope scope) {
        if (scope.level() == ScopeLevel.PLAN) {
            throw FranchiseException.invalid("Payout rules cannot be named plans");
        }
    }

    /**
     * @throws FranchiseException (INVALID) when the caller did not send the version of the row it is changing
     */
    static long requireVersion(Long version) {
        if (version == null || version < 0) {
            throw FranchiseException.invalid("The version of the row being changed is required");
        }
        return version;
    }

    /**
     * @throws FranchiseException (INVALID) when a limit is given and is below 1
     */
    static Integer positiveOrNull(Integer value, String what) {
        if (value != null && value < 1) {
            throw FranchiseException.invalid(what + " must be 1 or more");
        }
        return value;
    }
}
