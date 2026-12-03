package com.railcab.franchise.application;

import java.time.Clock;
import java.time.LocalDate;

import org.springframework.stereotype.Service;

import com.railcab.franchise.domain.CoreSettings;
import com.railcab.franchise.domain.FranchiseException;
import com.railcab.franchise.domain.FranchiseSettings;
import com.railcab.franchise.domain.FranchiseStore;
import com.railcab.franchise.domain.Paging;
import com.railcab.franchise.domain.audit.AuditRecorder;
import com.railcab.franchise.domain.fee.FeeSchedule;
import com.railcab.franchise.domain.fee.FeeScheduleStore;
import com.railcab.franchise.domain.fee.FeeTerms;
import com.railcab.franchise.domain.rule.EditPolicy;
import com.railcab.franchise.domain.rule.ScopeFilter;

/**
 * Keeps the fee schedule. A row that has not started can be edited, one in force can only be closed, one that has ended is fixed:
 * a new fee is a new row, so franchises already signed (and the version a posted entry used) are never affected. Every change is
 * audited with its before and after.
 */
@Service
public class FeeScheduleService implements FeeScheduleUseCase {

    private static final String SUBJECT = "FEE_SCHEDULE";

    private final FeeScheduleStore store;
    private final FranchiseStore franchises;
    private final CoreSettings core;
    private final FranchiseSettings franchiseSettings;
    private final AuditRecorder audit;
    private final Clock clock;

    public FeeScheduleService(FeeScheduleStore store, FranchiseStore franchises, CoreSettings core, FranchiseSettings franchiseSettings,
                              AuditRecorder audit, Clock clock) {
        this.store = store;
        this.franchises = franchises;
        this.core = core;
        this.franchiseSettings = franchiseSettings;
        this.audit = audit;
        this.clock = clock;
    }

    @Override
    public FeeSchedule create(String tenantId, String actorUserId, Command command) {
        if (command.scope() == null) {
            throw FranchiseException.invalid("The scope is required");
        }
        RuleInputs.rejectPlaceTypeScope(command.scope());
        RuleInputs.requireFranchise(franchises, tenantId, command.scope());
        EditPolicy.requireValidPeriod(command.effectiveFrom(), command.effectiveTo());
        FeeSchedule saved = store.insert(candidate(tenantId, java.util.UUID.randomUUID().toString(), command.scope(), command, 0, 0));
        audit.record(new AuditRecorder.Change(tenantId, actorUserId, "FEE_SCHEDULE_CREATED", SUBJECT, saved.id(), null, saved));
        return saved;
    }

    @Override
    public FeeSchedule update(String tenantId, String actorUserId, String id, Command command) {
        long expected = RuleInputs.requireVersion(command.version());
        FeeSchedule existing = get(tenantId, id);
        EditPolicy.requireValidPeriod(command.effectiveFrom(), command.effectiveTo());
        FeeSchedule candidate = candidate(tenantId, id, existing.scope(), command, existing.scheduleVersion(), existing.version());
        boolean unchanged = candidate.withPeriod(existing.effectiveFrom(), existing.effectiveTo()).equals(existing);
        EditPolicy.check(LocalDate.now(clock), existing.effectiveFrom(), existing.effectiveTo(), unchanged, command.effectiveFrom(), command.effectiveTo());
        FeeSchedule saved = store.update(candidate, expected);
        audit.record(new AuditRecorder.Change(tenantId, actorUserId, "FEE_SCHEDULE_UPDATED", SUBJECT, id, existing, saved));
        return saved;
    }

    @Override
    public FeeSchedule get(String tenantId, String id) {
        return store.find(tenantId, id).orElseThrow(() -> FranchiseException.notFound("Fee schedule not found: " + id));
    }

    @Override
    public Paging.Result<FeeSchedule> list(String tenantId, ScopeFilter filter, Paging.Query page) {
        return store.list(tenantId, filter, page);
    }

    private FeeSchedule candidate(String tenantId, String id, com.railcab.franchise.domain.rule.RuleScope scope, Command c, int scheduleVersion,
                                  long version) {
        if (c.terms() == null) {
            throw FranchiseException.invalid("The fee terms are required");
        }
        FeeTerms terms = c.terms().toTerms(core.defaultGstRateBp());
        Integer maxAgents = c.maxAgents() == null ? Integer.valueOf(core.agentCapDefault()) : RuleInputs.positiveOrNull(c.maxAgents(), "The most agents");
        return new FeeSchedule(id, tenantId, scope, terms, RuleInputs.currency(c.currency(), franchiseSettings.currency()), maxAgents,
                RuleInputs.positiveOrNull(c.maxMembers(), "The most members"), scheduleVersion, c.effectiveFrom(), c.effectiveTo(), version);
    }
}
