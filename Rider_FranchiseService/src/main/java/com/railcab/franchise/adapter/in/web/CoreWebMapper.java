package com.railcab.franchise.adapter.in.web;


import com.railcab.franchise.common.money.Money;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.List;

import com.railcab.franchise.adapter.in.web.CoreRequests.FeeTermsRequest;
import com.railcab.franchise.adapter.in.web.CoreRequests.PlanLineRequest;
import com.railcab.franchise.domain.EnumParser;
import com.railcab.franchise.domain.FranchiseException;
import com.railcab.franchise.domain.commission.CommissionParty;
import com.railcab.franchise.domain.commission.CommissionPlan.PlanLine;
import com.railcab.franchise.domain.commission.PlaceKey;
import com.railcab.franchise.domain.fee.FeeTermsDraft;
import com.railcab.franchise.domain.fee.FeeValueType;
import com.railcab.franchise.domain.fee.GstTreatment;
import com.railcab.franchise.domain.fee.PercentageBase;
import com.railcab.franchise.domain.location.LocationType;
import com.railcab.franchise.domain.named.NamedPlanCodes;
import com.railcab.franchise.domain.rule.RuleScope;
import com.railcab.franchise.domain.rule.ScopeFilter;
import com.railcab.franchise.domain.rule.ScopeLevel;

/** Turns request text into domain values: enumerations, days, scopes and fee terms. Failures are answered as 400. */
final class CoreWebMapper {

    private CoreWebMapper() {
    }

    static RuleScope scope(String level, String franchiseId, String cityCode, String vertical) {
        return new RuleScope(EnumParser.parse(ScopeLevel.class, level, "scopeLevel"), franchiseId, cityCode, vertical);
    }

    /**
     * As {@link #scope(String, String, String, String, String, String)} with the plan of a PLAN scope: {@code planCode}, else a code made
     * from {@code planName}; both are ignored for every other level.
     */
    static RuleScope scope(String level, String franchiseId, String cityCode, String vertical, String placeType, String countryCode, String planCode,
                           String planName) {
        ScopeLevel parsed = EnumParser.parse(ScopeLevel.class, level, "scopeLevel");
        if (parsed != ScopeLevel.PLAN) {
            return scope(level, franchiseId, cityCode, vertical, placeType, countryCode);
        }
        return new RuleScope(parsed, franchiseId, cityCode, vertical, null, null, NamedPlanCodes.codeOf(planCode, planName));
    }

    /**
     * As the named-plan scope with an event type: required for EVENT_TYPE_VERTICAL, optional for FRANCHISE, PLAN, CITY_VERTICAL and
     * PLACE_TYPE_VERTICAL (a plan for that one event), refused for VERTICAL and PLATFORM.
     */
    static RuleScope scope(String level, String franchiseId, String cityCode, String vertical, String placeType, String countryCode, String planCode,
                           String planName, String eventType) {
        ScopeLevel parsed = EnumParser.parse(ScopeLevel.class, level, "scopeLevel");
        if (parsed == ScopeLevel.EVENT_TYPE_VERTICAL) {
            return new RuleScope(parsed, franchiseId, cityCode, vertical, null, null, null, eventType);
        }
        RuleScope scope = scope(level, franchiseId, cityCode, vertical, placeType, countryCode, planCode, planName);
        boolean hasEvent = eventType != null && !eventType.isBlank();
        // the constructor refuses an event type where it does not belong (VERTICAL, PLATFORM, a scope without a vertical)
        return hasEvent ? new RuleScope(scope.level(), scope.franchiseId(), scope.cityCode(), scope.vertical(), scope.placeType(),
                scope.countryCode(), scope.planCode(), eventType) : scope;
    }

    /** As {@link #scope(String, String, String, String)} with the place type and country of a PLACE_TYPE_VERTICAL scope (both blank for every other level). */
    static RuleScope scope(String level, String franchiseId, String cityCode, String vertical, String placeType, String countryCode) {
        return new RuleScope(EnumParser.parse(ScopeLevel.class, level, "scopeLevel"), franchiseId, cityCode, vertical,
                EnumParser.parseOrNull(LocationType.class, placeType, "placeType"), countryCode);
    }

    /** A place to look the place-type tier up for, from a type and an optional country; null when no type is given. */
    static PlaceKey place(String placeType, String countryCode) {
        LocationType type = EnumParser.parseOrNull(LocationType.class, placeType, "placeType");
        return type == null ? null : new PlaceKey(type, countryCode == null ? "" : countryCode.trim().toUpperCase(java.util.Locale.ROOT));
    }

    /** A day written yyyy-MM-dd, or null when blank. */
    static LocalDate day(String value, String what) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return LocalDate.parse(value.trim());
        } catch (DateTimeParseException e) {
            throw FranchiseException.invalid(what + " must be a real day written yyyy-MM-dd");
        }
    }

    static LocalDate requiredDay(String value, String what) {
        LocalDate day = day(value, what);
        if (day == null) {
            throw FranchiseException.invalid(what + " is required");
        }
        return day;
    }

    /** The amounts of a fee (fixed, minimum, maximum), any of them null; none for no fee. */
    static Money[] amounts(FeeTermsRequest r) {
        return r == null ? new Money[0] : new Money[] {r.fixedAmount(), r.minAmount(), r.maxAmount()};
    }

    /**
     * The fee draft, its amounts in {@code currency} (null: any).
     *
     * @throws FranchiseException INVALID when an amount is in another currency
     */
    static FeeTermsDraft terms(FeeTermsRequest r, String currency) {
        if (r == null) {
            return null;
        }
        return new FeeTermsDraft(EnumParser.parse(FeeValueType.class, r.feeType(), "feeType"), WebMoney.valueIn(r.fixedAmount(), currency, "fixedAmount"),
                r.percentageBp(), EnumParser.parseOrNull(PercentageBase.class, r.percentageBase(), "percentageBase"),
                WebMoney.valueIn(r.minAmount(), currency, "minAmount"), WebMoney.valueIn(r.maxAmount(), currency, "maxAmount"),
                EnumParser.parseOrNull(GstTreatment.class, r.gstTreatment(), "gstTreatment"), r.gstRateBp());
    }

    /** The plan lines, their amounts in {@code currency}. */
    static List<PlanLine> lines(List<PlanLineRequest> requests, String currency) {
        return requests.stream().map(r -> line(r, currency)).toList();
    }

    /**
     * One plan line, its amounts in {@code currency}.
     *
     * @throws FranchiseException INVALID when an amount is in another currency
     */
    static PlanLine line(PlanLineRequest r, String currency) {
        FeeValueType type = r.valueType() == null || r.valueType().isBlank() ? FeeValueType.PERCENTAGE : EnumParser.parse(FeeValueType.class, r.valueType(), "valueType");
        return new PlanLine(EnumParser.parse(CommissionParty.class, r.party(), "party"), type, r.basisPoints() == null ? 0 : r.basisPoints(),
                WebMoney.valueIn(r.fixedAmount(), currency, "fixedAmount"), WebMoney.valueIn(r.minAmount(), currency, "minAmount"),
                WebMoney.valueIn(r.maxAmount(), currency, "maxAmount"), r.active() == null || r.active());
    }

    static RoundingMode rounding(String value) {
        return EnumParser.parseOrNull(RoundingMode.class, value, "roundingMode");
    }

    static ScopeFilter filter(String level, String franchiseId, String cityCode, String vertical, String activeOn) {
        return new ScopeFilter(EnumParser.parseOrNull(ScopeLevel.class, level, "scopeLevel"), franchiseId, cityCode, vertical, day(activeOn, "activeOn"));
    }
}
