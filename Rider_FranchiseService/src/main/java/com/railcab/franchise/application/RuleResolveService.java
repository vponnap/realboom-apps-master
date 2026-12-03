package com.railcab.franchise.application;

import java.time.Clock;
import java.time.LocalDate;
import java.util.Optional;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import com.railcab.franchise.domain.FranchiseException;
import com.railcab.franchise.domain.commission.CommissionPlan;
import com.railcab.franchise.domain.commission.CommissionTierSettings;
import com.railcab.franchise.domain.commission.PlaceKey;
import com.railcab.franchise.domain.commission.PlaceTypeTierComparison;
import com.railcab.franchise.domain.rule.ScopeResolver.Resolved;

/** Resolves a rule through {@link RuleResolver} and says which scope it came from. */
@Service
public class RuleResolveService implements RuleResolveUseCase {

    private final RuleResolver resolver;
    private final Clock clock;
    private final CommissionTierSettings tierSettings;
    private final FranchisePlaceLookup places;

    /** A resolver without the place-type tier (OFF). */
    public RuleResolveService(RuleResolver resolver, Clock clock) {
        this(resolver, clock, CommissionTierSettings.off(), null);
    }

    @Autowired
    public RuleResolveService(RuleResolver resolver, Clock clock, CommissionTierSettings tierSettings, FranchisePlaceLookup places) {
        this.resolver = resolver;
        this.clock = clock;
        this.tierSettings = tierSettings;
        this.places = places;
    }

    @Override
    public Resolution resolve(String tenantId, Kind kind, String franchiseId, String cityCode, String vertical, LocalDate date) {
        return resolve(tenantId, kind, franchiseId, cityCode, vertical, date, null);
    }

    @Override
    public Resolution resolve(String tenantId, Kind kind, String franchiseId, String cityCode, String vertical, LocalDate date, PlaceKey place) {
        LocalDate day = date == null ? LocalDate.now(clock) : date;
        if (kind == Kind.COMMISSION_PLAN && tierSettings.mode().looksUpTier()) {
            return resolveCommission(tenantId, franchiseId, cityCode, vertical, day, place);
        }
        Optional<? extends Resolved<?>> found = switch (kind) {
            case FEE_SCHEDULE -> resolver.feeSchedule(tenantId, franchiseId, cityCode, vertical, day);
            case COMMISSION_PLAN -> resolver.commissionPlan(tenantId, franchiseId, cityCode, vertical, day);
            case REFERRAL_PLAN -> resolver.referralPlan(tenantId, franchiseId, cityCode, vertical, day);
            case PAYOUT_RULE -> resolver.payoutRule(tenantId, franchiseId, cityCode, vertical, day);
        };
        Resolved<?> resolved = found.orElseThrow(() -> FranchiseException.notFound("No " + kind + " is in force on " + day + " for this franchise, city and vertical"));
        return new Resolution(kind, day, resolved.scope(), resolved.rule());
    }

    /** A commission plan with the place-type tier: the applied plan, and what the tier-aware lookup found next to it. */
    private Resolution resolveCommission(String tenantId, String franchiseId, String cityCode, String vertical, LocalDate day, PlaceKey place) {
        PlaceKey where = place != null ? place
                : places == null ? null : places.placeOf(tenantId, franchiseId, vertical).orElse(null);
        PlaceTypeTierComparison found = resolver.commissionPlan(tenantId, franchiseId, cityCode, vertical, day, where, tierSettings.mode());
        Resolved<CommissionPlan> applied = found.applied().orElseThrow(() -> FranchiseException
                .notFound("No " + Kind.COMMISSION_PLAN + " is in force on " + day + " for this franchise, city and vertical"));
        Resolved<CommissionPlan> tier = found.withTier().orElse(null);
        return new Resolution(Kind.COMMISSION_PLAN, day, applied.scope(), applied.rule(), tierSettings.mode(),
                tier == null ? null : tier.scope(), tier == null ? null : tier.rule());
    }
}
