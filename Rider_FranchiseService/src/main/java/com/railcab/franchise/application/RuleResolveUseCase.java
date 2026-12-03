package com.railcab.franchise.application;

import java.time.LocalDate;

import com.railcab.franchise.domain.commission.PlaceKey;
import com.railcab.franchise.domain.commission.PlaceTypeTierMode;
import com.railcab.franchise.domain.rule.RuleScope;

/** Shows which money rule applies, and from which scope it came, so an administrator can see what is in force. */
public interface RuleResolveUseCase {

    /** Which kind of rule to resolve. */
    enum Kind {
        FEE_SCHEDULE,
        COMMISSION_PLAN,
        REFERRAL_PLAN,
        PAYOUT_RULE
    }

    /**
     * @param scope the scope the rule was found in (not the one asked for)
     * @param rule  the fee schedule row, commission plan, referral plan or payout rule
     * @param tierMode  for a commission plan, the mode of the place-type tier (OFF, SHADOW or ON); null for every other kind
     * @param tierScope for a commission plan in SHADOW or ON mode, the scope the place-type-aware lookup found its plan in (the tier
     *                  matched when its level is PLACE_TYPE_VERTICAL); null when that lookup was not made or found nothing
     * @param tierRule  the commission plan that lookup found; in SHADOW mode it is only what the tier would apply, {@code rule} stays the applied plan
     */
    record Resolution(Kind kind, LocalDate date, RuleScope scope, Object rule, PlaceTypeTierMode tierMode, RuleScope tierScope, Object tierRule) {

        /** A resolution with no place-type tier information. */
        public Resolution(Kind kind, LocalDate date, RuleScope scope, Object rule) {
            this(kind, date, scope, rule, null, null, null);
        }
    }

    /**
     * @param franchiseId the franchise, optional
     * @param cityCode    the city, optional
     * @param vertical    the vertical, optional
     * @param date        the day; today when null
     * @throws com.railcab.franchise.domain.FranchiseException (NOT_FOUND) when no scope has a rule in force that day
     */
    Resolution resolve(String tenantId, Kind kind, String franchiseId, String cityCode, String vertical, LocalDate date);

    /**
     * As above; for a commission plan {@code place} is the place to look the place-type tier up for. When it is null and the franchise
     * and vertical are given, it is the place the franchise covers for the vertical.
     */
    Resolution resolve(String tenantId, Kind kind, String franchiseId, String cityCode, String vertical, LocalDate date, PlaceKey place);
}
