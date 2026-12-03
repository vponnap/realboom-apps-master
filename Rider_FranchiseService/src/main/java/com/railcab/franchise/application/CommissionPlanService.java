package com.railcab.franchise.application;

import java.time.Clock;
import java.time.LocalDate;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import com.railcab.franchise.domain.CoreSettings;
import com.railcab.franchise.domain.FranchiseException;
import com.railcab.franchise.domain.FranchiseStore;
import com.railcab.franchise.domain.Paging;
import com.railcab.franchise.domain.audit.AuditRecorder;
import com.railcab.franchise.domain.commission.CommissionPlan;
import com.railcab.franchise.domain.commission.CommissionPlanStore;
import com.railcab.franchise.domain.rule.EditPolicy;
import com.railcab.franchise.domain.rule.RuleScope;
import com.railcab.franchise.domain.rule.ScopeFilter;

/**
 * Keeps the commission plans. The validation of the lines (they add up, fixed lines first, no negative value, the agent share
 * inside its bounds) is the plan's own; this class fills the defaults from the settings, applies the edit policy (a plan in force
 * can only be closed) and audits every change with its before and after.
 */
@Service
public class CommissionPlanService implements CommissionPlanUseCase {

    private static final String SUBJECT = "COMMISSION_PLAN";

    private final CommissionPlanStore store;
    private final FranchiseStore franchises;
    private final CoreSettings core;
    private final AuditRecorder audit;
    private final Clock clock;
    private final CommissionPlanFactory factory;
    private final EventTypeCatalog eventTypes;

    /** Without the event type catalog: a plan's event type is checked only for its form. */
    public CommissionPlanService(CommissionPlanStore store, FranchiseStore franchises, CoreSettings core, AuditRecorder audit, Clock clock) {
        this(store, franchises, core, audit, clock, null);
    }

    @Autowired
    public CommissionPlanService(CommissionPlanStore store, FranchiseStore franchises, CoreSettings core, AuditRecorder audit, Clock clock,
                                 EventTypeCatalog eventTypes) {
        this.eventTypes = eventTypes;
        this.store = store;
        this.franchises = franchises;
        this.core = core;
        this.factory = new CommissionPlanFactory(core);
        this.audit = audit;
        this.clock = clock;
    }

    @Override
    public CommissionPlanStore.Stored create(String tenantId, String actorUserId, Command command) {
        if (command.scope() == null) {
            throw FranchiseException.invalid("The scope is required");
        }
        RuleInputs.requireFranchise(franchises, tenantId, command.scope());
        if (eventTypes != null && !command.scope().eventType().isEmpty()) {
            // A new plan (at any level) may only name an event type the organization's catalog has switched on (400 UNKNOWN_EVENT_TYPE otherwise).
            // Plans saved before the catalog keep working: a plan's scope never changes, so updates are not checked again.
            eventTypes.requireActive(tenantId, command.scope().eventType());
        }
        EditPolicy.requireValidPeriod(command.effectiveFrom(), command.effectiveTo());
        CommissionPlan saved = store.insertNextVersion(candidate(tenantId, UUID.randomUUID().toString(), command.scope(), command, 1));
        audit.record(new AuditRecorder.Change(tenantId, actorUserId, "COMMISSION_PLAN_CREATED", SUBJECT, saved.id(), null, saved));
        return store.find(tenantId, saved.id()).orElseThrow();
    }

    @Override
    public CommissionPlanStore.Stored update(String tenantId, String actorUserId, String id, Command command) {
        long expected = RuleInputs.requireVersion(command.version());
        CommissionPlanStore.Stored existing = store.find(tenantId, id)
                .orElseThrow(() -> FranchiseException.notFound("Commission plan not found: " + id));
        EditPolicy.requireValidPeriod(command.effectiveFrom(), command.effectiveTo());
        CommissionPlan current = existing.plan();
        CommissionPlan candidate = candidate(tenantId, id, current.scope(), command, current.version());
        boolean unchanged = candidate.withPeriod(current.effectiveFrom(), current.effectiveTo()).equals(current);
        EditPolicy.check(LocalDate.now(clock), current.effectiveFrom(), current.effectiveTo(), unchanged, command.effectiveFrom(), command.effectiveTo());
        CommissionPlanStore.Stored saved = store.update(candidate, expected);
        audit.record(new AuditRecorder.Change(tenantId, actorUserId, "COMMISSION_PLAN_UPDATED", SUBJECT, id, current, saved.plan()));
        return saved;
    }

    @Override
    public CommissionPlanStore.Stored get(String tenantId, String id) {
        return store.find(tenantId, id).orElseThrow(() -> FranchiseException.notFound("Commission plan not found: " + id));
    }

    @Override
    public Paging.Result<CommissionPlanStore.Stored> list(String tenantId, ScopeFilter filter, Paging.Query page) {
        return store.list(tenantId, filter, page);
    }

    private CommissionPlan candidate(String tenantId, String id, RuleScope scope, Command c, int version) {
        return factory.candidate(tenantId, id, scope, c, version);
    }
}
