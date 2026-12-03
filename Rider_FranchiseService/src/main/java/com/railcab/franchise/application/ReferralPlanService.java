package com.railcab.franchise.application;

import java.time.Clock;
import java.time.LocalDate;
import java.util.UUID;

import org.springframework.stereotype.Service;

import com.railcab.franchise.domain.FranchiseException;
import com.railcab.franchise.domain.FranchiseStore;
import com.railcab.franchise.domain.Paging;
import com.railcab.franchise.domain.audit.AuditRecorder;
import com.railcab.franchise.domain.referral.ReferralPlan;
import com.railcab.franchise.domain.referral.ReferralPlanStore;
import com.railcab.franchise.domain.rule.EditPolicy;
import com.railcab.franchise.domain.rule.RuleScope;
import com.railcab.franchise.domain.rule.ScopeFilter;

/** Keeps the referral plans: same edit policy as the other money rules, every change audited with its before and after. */
@Service
public class ReferralPlanService implements ReferralPlanUseCase {

    private static final String SUBJECT = "REFERRAL_PLAN";

    private final ReferralPlanStore store;
    private final FranchiseStore franchises;
    private final AuditRecorder audit;
    private final Clock clock;

    public ReferralPlanService(ReferralPlanStore store, FranchiseStore franchises, AuditRecorder audit, Clock clock) {
        this.store = store;
        this.franchises = franchises;
        this.audit = audit;
        this.clock = clock;
    }

    @Override
    public ReferralPlan create(String tenantId, String actorUserId, Command command) {
        if (command.scope() == null) {
            throw FranchiseException.invalid("The scope is required");
        }
        RuleInputs.rejectPlaceTypeScope(command.scope());
        RuleInputs.requireFranchise(franchises, tenantId, command.scope());
        EditPolicy.requireValidPeriod(command.effectiveFrom(), command.effectiveTo());
        ReferralPlan saved = store.insert(candidate(tenantId, UUID.randomUUID().toString(), command.scope(), command, 0, 0));
        audit.record(new AuditRecorder.Change(tenantId, actorUserId, "REFERRAL_PLAN_CREATED", SUBJECT, saved.id(), null, saved));
        return saved;
    }

    @Override
    public ReferralPlan update(String tenantId, String actorUserId, String id, Command command) {
        long expected = RuleInputs.requireVersion(command.version());
        ReferralPlan existing = get(tenantId, id);
        EditPolicy.requireValidPeriod(command.effectiveFrom(), command.effectiveTo());
        ReferralPlan candidate = candidate(tenantId, id, existing.scope(), command, existing.ruleVersion(), existing.version());
        boolean unchanged = candidate.withPeriod(existing.effectiveFrom(), existing.effectiveTo()).equals(existing);
        EditPolicy.check(LocalDate.now(clock), existing.effectiveFrom(), existing.effectiveTo(), unchanged, command.effectiveFrom(), command.effectiveTo());
        ReferralPlan saved = store.update(candidate, expected);
        audit.record(new AuditRecorder.Change(tenantId, actorUserId, "REFERRAL_PLAN_UPDATED", SUBJECT, id, existing, saved));
        return saved;
    }

    @Override
    public ReferralPlan get(String tenantId, String id) {
        return store.find(tenantId, id).orElseThrow(() -> FranchiseException.notFound("Referral plan not found: " + id));
    }

    @Override
    public Paging.Result<ReferralPlan> list(String tenantId, ScopeFilter filter, Paging.Query page) {
        return store.list(tenantId, filter, page);
    }

    private static ReferralPlan candidate(String tenantId, String id, RuleScope scope, Command c, int ruleVersion, long version) {
        if (c.rate() == null) {
            throw FranchiseException.invalid("The referral rate is required");
        }
        return new ReferralPlan(id, tenantId, scope, c.rate(), ReferralPlan.FIXED_LEVELS, c.maxReferralsPerMember(), ruleVersion,
                c.effectiveFrom(), c.effectiveTo(), version);
    }
}
