package com.railcab.franchise.application;

import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import org.springframework.stereotype.Service;

import com.railcab.franchise.domain.FranchiseException;
import com.railcab.franchise.domain.FranchiseModels.FranchiseView;
import com.railcab.franchise.domain.FranchiseStore;
import com.railcab.franchise.domain.commission.CommissionConstants;
import com.railcab.franchise.domain.commission.CommissionParty;
import com.railcab.franchise.domain.commission.CommissionPlan.PlanLine;
import com.railcab.franchise.domain.commission.CommissionPlanStore;
import com.railcab.franchise.domain.commission.DefaultPlanConstants;
import com.railcab.franchise.domain.fee.GstTreatment;
import com.railcab.franchise.domain.rule.RuleScope;

/**
 * Creates the default plans of a franchise-model ride organization through {@link CommissionPlanUseCase}, so each one is validated,
 * versioned and audited like a plan an administrator adds by hand. Each plan is created on its own: should one fail, the ones before it
 * stay and asking again creates the rest.
 */
@Service
public class DefaultCommissionPlansService implements DefaultCommissionPlansUseCase {

    private final CommissionPlanUseCase plans;
    private final CommissionPlanStore store;
    private final FranchiseStore franchises;
    private final Clock clock;

    public DefaultCommissionPlansService(CommissionPlanUseCase plans, CommissionPlanStore store, FranchiseStore franchises, Clock clock) {
        this.plans = plans;
        this.store = store;
        this.franchises = franchises;
        this.clock = clock;
    }

    @Override
    public List<Result> apply(String tenantId, String actorUserId, Command command) {
        Command c = command == null ? new Command(null, null, null) : command;
        LocalDate from = c.effectiveFrom() == null ? LocalDate.now(clock) : c.effectiveFrom();
        int rideProvider = share(c.rideProviderBp(), DefaultPlanConstants.RIDE_PROVIDER_BP, "rideProviderBp");
        int subscriptionOwner = share(c.subscriptionOwnerBp(), DefaultPlanConstants.SUBSCRIPTION_OWNER_BP, "subscriptionOwnerBp");
        String app = DefaultPlanConstants.RIDE_APPLICATION;
        List<Result> results = new ArrayList<>();
        // company-run drivers: their subscription goes wholly to the platform (D8)
        results.add(ensure(tenantId, actorUserId, RuleScope.ofEventType(DefaultPlanConstants.SUBSCRIPTION_EVENT, app), from,
                CommissionParty.PLATFORM, CommissionConstants.BASIS_POINTS_TOTAL, CommissionParty.PROVIDER, false));
        // company-run drivers and drivers not linked to a franchise: without an organization-level ride plan their sale finds no plan
        // (D9); an organization-wide plan the admin set for the ride app (every event) is kept, the default never overrides it
        results.add(ensure(tenantId, actorUserId, RuleScope.ofEventType(DefaultPlanConstants.RIDE_EVENT, app), from,
                CommissionParty.PROVIDER, rideProvider, CommissionParty.PLATFORM, store.exists(tenantId, RuleScope.ofVertical(app))));
        for (FranchiseView franchise : franchises.list(tenantId, null)) {
            if (franchise.applications().stream().noneMatch(a -> app.equals(a.applicationCode()))) {
                continue;
            }
            RuleScope own = RuleScope.ofFranchise(franchise.unitId(), app);
            // a franchise that already has its own ride plan for every event keeps it: the default never overrides an admin's plan
            results.add(ensure(tenantId, actorUserId, own.withEventType(DefaultPlanConstants.RIDE_EVENT), from,
                    CommissionParty.PROVIDER, rideProvider, CommissionParty.PLATFORM, store.exists(tenantId, own)));
            results.add(ensure(tenantId, actorUserId, own.withEventType(DefaultPlanConstants.SUBSCRIPTION_EVENT), from,
                    CommissionParty.OWNER, subscriptionOwner, CommissionParty.PLATFORM, false));
        }
        return results;
    }

    /**
     * The plan of {@code scope}: kept when the scope (or, with {@code keep}, a wider plan the admin set) already has one, else created
     * with {@code mainBp} to {@code main} and the rest to {@code other}; the bigger share is the remainder that takes rounding.
     */
    private Result ensure(String tenantId, String actorUserId, RuleScope scope, LocalDate from, CommissionParty main, int mainBp,
                          CommissionParty other, boolean keep) {
        if (keep || store.exists(tenantId, scope)) {
            return new Result(scope, Outcome.EXISTING, null);
        }
        int otherBp = CommissionConstants.BASIS_POINTS_TOTAL - mainBp;
        List<PlanLine> lines = otherBp == 0 ? List.of(new PlanLine(main, mainBp))
                : List.of(new PlanLine(main, mainBp), new PlanLine(other, otherBp));
        CommissionParty remainder = mainBp >= otherBp ? main : other;
        CommissionPlanStore.Stored saved = plans.create(tenantId, actorUserId, new CommissionPlanUseCase.Command(scope, from, null,
                GstTreatment.NOT_APPLICABLE, null, null, remainder, null, null, null, null, lines, null));
        return new Result(scope, Outcome.CREATED, saved.plan().id());
    }

    private static int share(Integer value, int fallback, String what) {
        int bp = value == null ? fallback : value;
        if (bp < 0 || bp > CommissionConstants.BASIS_POINTS_TOTAL) {
            throw FranchiseException.invalid(what + " must be 0 to " + CommissionConstants.BASIS_POINTS_TOTAL + " basis points");
        }
        return bp;
    }
}
