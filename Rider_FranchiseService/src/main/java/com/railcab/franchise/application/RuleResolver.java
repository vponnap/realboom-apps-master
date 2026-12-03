package com.railcab.franchise.application;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import com.railcab.franchise.domain.commission.CommissionPlan;
import com.railcab.franchise.domain.commission.CommissionPlanStore;
import com.railcab.franchise.domain.commission.PlaceKey;
import com.railcab.franchise.domain.commission.PlaceTypeTierComparison;
import com.railcab.franchise.domain.commission.PlaceTypeTierMode;
import com.railcab.franchise.domain.fee.FeeSchedule;
import com.railcab.franchise.domain.fee.FeeScheduleStore;
import com.railcab.franchise.domain.named.NamedPlanKind;
import com.railcab.franchise.domain.named.PlanLinkStore;
import com.railcab.franchise.domain.payout.PayoutRule;
import com.railcab.franchise.domain.payout.PayoutRuleStore;
import com.railcab.franchise.domain.referral.ReferralPlan;
import com.railcab.franchise.domain.referral.ReferralPlanStore;
import com.railcab.franchise.domain.rule.RuleScope;
import com.railcab.franchise.domain.rule.ScopeResolver;
import com.railcab.franchise.domain.rule.ScopeResolver.Resolved;

/**
 * Finds the money rule in force on a day. Precedence, most specific first: the franchise (for the vertical, then for any
 * vertical), the named plan the franchise is linked to (fee, commission and referral plans), the city with the vertical, the vertical,
 * the platform default. Inside one scope the row in force with the
 * highest version wins (periods of one scope never overlap, so at most one is in force).
 */
@Component
public class RuleResolver {

    private final FeeScheduleStore fees;
    private final CommissionPlanStore plans;
    private final ReferralPlanStore referrals;
    private final PayoutRuleStore payouts;
    private final PlanLinkStore links;

    /** A resolver that knows no named-plan links (the franchise's own rules, then city, place type, vertical and platform). */
    public RuleResolver(FeeScheduleStore fees, CommissionPlanStore plans, ReferralPlanStore referrals, PayoutRuleStore payouts) {
        this(fees, plans, referrals, payouts, null);
    }

    /** @param links the named plans franchises are linked to; looked at right after the franchise's own rules */
    @Autowired
    public RuleResolver(FeeScheduleStore fees, CommissionPlanStore plans, ReferralPlanStore referrals, PayoutRuleStore payouts, PlanLinkStore links) {
        this.fees = fees;
        this.plans = plans;
        this.referrals = referrals;
        this.payouts = payouts;
        this.links = links;
    }

    public Optional<Resolved<FeeSchedule>> feeSchedule(String tenantId, String franchiseId, String cityCode, String vertical, LocalDate day) {
        return ScopeResolver.resolve(candidates(tenantId, NamedPlanKind.FEE_SCHEDULE, franchiseId, cityCode, vertical),
                scope -> fees.findEffective(tenantId, scope, day));
    }

    public Optional<Resolved<CommissionPlan>> commissionPlan(String tenantId, String franchiseId, String cityCode, String vertical, LocalDate day) {
        return commissionPlan(tenantId, franchiseId, cityCode, vertical, day, (String) null);
    }

    /**
     * The commission plan for a posting of {@code eventType}: the usual precedence where, at each level that names the vertical
     * (franchise, linked named plan, city, place type), the level's row for the event type comes right before its row without one, and
     * the vertical's event-type plan sits between the place-type tier and the vertical plan (see {@link RuleScope#precedence}). A null
     * or blank event type gives exactly the plan without it.
     */
    public Optional<Resolved<CommissionPlan>> commissionPlan(String tenantId, String franchiseId, String cityCode, String vertical, LocalDate day,
                                                             String eventType) {
        return ScopeResolver.resolve(
                RuleScope.withLinkedPlan(RuleScope.precedence(franchiseId, cityCode, vertical, null, null, eventType),
                        linkedPlan(tenantId, NamedPlanKind.COMMISSION_PLAN, franchiseId, vertical), eventType),
                scope -> plans.findEffective(tenantId, scope, day));
    }

    /**
     * The commission plan with the place-type tier taken into account, according to {@code mode}. OFF, and any call with no place,
     * gives exactly {@link #commissionPlan}. SHADOW applies that same plan and also looks up what the tier-aware precedence (franchise,
     * city, <em>place type of the place in its country, place type in every country</em>, vertical, platform) would give, for the
     * caller to compare. ON applies the tier-aware plan.
     *
     * @param place where the franchise covers the application; null when it covers none
     */
    public PlaceTypeTierComparison commissionPlan(String tenantId, String franchiseId, String cityCode, String vertical, LocalDate day,
                                                  PlaceKey place, PlaceTypeTierMode mode) {
        return commissionPlan(tenantId, franchiseId, cityCode, vertical, day, place, mode, null);
    }

    /** As the place-type comparison above, also taking the posting's event type into account (null: none). */
    public PlaceTypeTierComparison commissionPlan(String tenantId, String franchiseId, String cityCode, String vertical, LocalDate day,
                                                  PlaceKey place, PlaceTypeTierMode mode, String eventType) {
        Optional<Resolved<CommissionPlan>> current = commissionPlan(tenantId, franchiseId, cityCode, vertical, day, eventType);
        if (mode == null || !mode.looksUpTier() || place == null) {
            return PlaceTypeTierComparison.untiered(mode == null ? PlaceTypeTierMode.OFF : mode, current);
        }
        Optional<Resolved<CommissionPlan>> tiered = ScopeResolver.resolve(
                RuleScope.withLinkedPlan(RuleScope.precedence(franchiseId, cityCode, vertical, place.type(), place.countryCode(), eventType),
                        linkedPlan(tenantId, NamedPlanKind.COMMISSION_PLAN, franchiseId, vertical), eventType),
                scope -> plans.findEffective(tenantId, scope, day));
        return new PlaceTypeTierComparison(mode, mode.appliesTier() ? tiered : current, tiered);
    }

    public Optional<Resolved<ReferralPlan>> referralPlan(String tenantId, String franchiseId, String cityCode, String vertical, LocalDate day) {
        return ScopeResolver.resolve(candidates(tenantId, NamedPlanKind.REFERRAL_PLAN, franchiseId, cityCode, vertical),
                scope -> referrals.findEffective(tenantId, scope, day));
    }

    public Optional<Resolved<PayoutRule>> payoutRule(String tenantId, String franchiseId, String cityCode, String vertical, LocalDate day) {
        return ScopeResolver.resolve(RuleScope.precedence(franchiseId, cityCode, vertical), scope -> payouts.findEffective(tenantId, scope, day));
    }

    /** The scopes to look in for a kind of rule: the usual precedence with the franchise's linked named plan after its own rules. */
    private List<RuleScope> candidates(String tenantId, NamedPlanKind kind, String franchiseId, String cityCode, String vertical) {
        return RuleScope.withLinkedPlan(RuleScope.precedence(franchiseId, cityCode, vertical), linkedPlan(tenantId, kind, franchiseId, vertical));
    }

    /** The named plan of {@code kind} the franchise's application follows, or null (no franchise, no vertical or no link). */
    private RuleScope linkedPlan(String tenantId, NamedPlanKind kind, String franchiseId, String vertical) {
        if (links == null || franchiseId == null || franchiseId.isBlank() || vertical == null || vertical.isBlank()) {
            return null;
        }
        return links.find(tenantId, franchiseId, vertical, kind).map(code -> RuleScope.ofPlan(code, vertical)).orElse(null);
    }
}
