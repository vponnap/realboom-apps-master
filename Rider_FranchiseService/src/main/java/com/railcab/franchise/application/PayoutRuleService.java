package com.railcab.franchise.application;

import java.time.Clock;
import java.time.LocalDate;
import java.util.UUID;

import org.springframework.stereotype.Service;

import com.railcab.franchise.domain.CoreSettings;
import com.railcab.franchise.domain.FranchiseException;
import com.railcab.franchise.domain.FranchiseSettings;
import com.railcab.franchise.domain.FranchiseStore;
import com.railcab.franchise.domain.Paging;
import com.railcab.franchise.domain.audit.AuditRecorder;
import com.railcab.franchise.domain.fee.FeeTerms;
import com.railcab.franchise.domain.fee.FeeValueType;
import com.railcab.franchise.domain.fee.PercentageBase;
import com.railcab.franchise.domain.payout.PayoutRule;
import com.railcab.franchise.domain.payout.PayoutRuleStore;
import com.railcab.franchise.domain.rule.EditPolicy;
import com.railcab.franchise.domain.rule.RuleScope;
import com.railcab.franchise.domain.rule.ScopeFilter;

/** Keeps the payout rules: same edit policy as the other money rules, every change audited with its before and after. */
@Service
public class PayoutRuleService implements PayoutRuleUseCase {

    private static final String SUBJECT = "PAYOUT_RULE";

    private final PayoutRuleStore store;
    private final FranchiseStore franchises;
    private final CoreSettings core;
    private final FranchiseSettings franchiseSettings;
    private final AuditRecorder audit;
    private final Clock clock;

    public PayoutRuleService(PayoutRuleStore store, FranchiseStore franchises, CoreSettings core, FranchiseSettings franchiseSettings,
                             AuditRecorder audit, Clock clock) {
        this.store = store;
        this.franchises = franchises;
        this.core = core;
        this.franchiseSettings = franchiseSettings;
        this.audit = audit;
        this.clock = clock;
    }

    @Override
    public PayoutRule create(String tenantId, String actorUserId, Command command) {
        if (command.scope() == null) {
            throw FranchiseException.invalid("The scope is required");
        }
        RuleInputs.rejectPlaceTypeScope(command.scope());
        RuleInputs.rejectPlanScope(command.scope());
        RuleInputs.requireFranchise(franchises, tenantId, command.scope());
        EditPolicy.requireValidPeriod(command.effectiveFrom(), command.effectiveTo());
        PayoutRule saved = store.insert(candidate(tenantId, UUID.randomUUID().toString(), command.scope(), command, 0, 0));
        audit.record(new AuditRecorder.Change(tenantId, actorUserId, "PAYOUT_RULE_CREATED", SUBJECT, saved.id(), null, saved));
        return saved;
    }

    @Override
    public PayoutRule update(String tenantId, String actorUserId, String id, Command command) {
        long expected = RuleInputs.requireVersion(command.version());
        PayoutRule existing = get(tenantId, id);
        EditPolicy.requireValidPeriod(command.effectiveFrom(), command.effectiveTo());
        PayoutRule candidate = candidate(tenantId, id, existing.scope(), command, existing.ruleVersion(), existing.version());
        boolean unchanged = candidate.withPeriod(existing.effectiveFrom(), existing.effectiveTo()).equals(existing);
        EditPolicy.check(LocalDate.now(clock), existing.effectiveFrom(), existing.effectiveTo(), unchanged, command.effectiveFrom(), command.effectiveTo());
        PayoutRule saved = store.update(candidate, expected);
        audit.record(new AuditRecorder.Change(tenantId, actorUserId, "PAYOUT_RULE_UPDATED", SUBJECT, id, existing, saved));
        return saved;
    }

    @Override
    public PayoutRule get(String tenantId, String id) {
        return store.find(tenantId, id).orElseThrow(() -> FranchiseException.notFound("Payout rule not found: " + id));
    }

    @Override
    public Paging.Result<PayoutRule> list(String tenantId, ScopeFilter filter, Paging.Query page) {
        return store.list(tenantId, filter, page);
    }

    private PayoutRule candidate(String tenantId, String id, RuleScope scope, Command c, int ruleVersion, long version) {
        FeeTerms fee = c.fee() == null ? null : c.fee().toTerms(core.defaultGstRateBp());
        if (fee != null && fee.feeType() == FeeValueType.PERCENTAGE && fee.percentageBase() != PercentageBase.PAYOUT_AMOUNT) {
            throw FranchiseException.invalid("A percentage payout fee is taken of PAYOUT_AMOUNT");
        }
        if (c.minimumAmount() == null && fee == null) {
            throw FranchiseException.invalid("A payout rule needs a minimum amount, a fee, or both");
        }
        return new PayoutRule(id, tenantId, scope, c.minimumAmount(), fee, RuleInputs.currency(c.currency(), franchiseSettings.currency()),
                ruleVersion, c.effectiveFrom(), c.effectiveTo(), version);
    }
}
