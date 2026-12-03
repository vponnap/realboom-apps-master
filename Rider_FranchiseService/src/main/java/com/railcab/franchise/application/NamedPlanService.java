package com.railcab.franchise.application;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

import org.springframework.stereotype.Service;

import com.railcab.franchise.domain.audit.AuditRecorder;
import com.railcab.franchise.domain.FranchiseException;
import com.railcab.franchise.domain.UamAccess;
import com.railcab.franchise.domain.named.NamedPlan;
import com.railcab.franchise.domain.named.NamedPlanConstants;
import com.railcab.franchise.domain.named.NamedPlanKind;
import com.railcab.franchise.domain.named.NamedPlanStore;
import com.railcab.franchise.domain.rule.RuleScope;
import com.railcab.franchise.domain.rule.ScopeLevel;

/** Keeps the catalogue of named plans; every new plan and every rename is audited with its before and after. */
@Service
public class NamedPlanService implements NamedPlanUseCase {

    private static final String SUBJECT = "FRANCHISE_NAMED_PLAN";

    private final NamedPlanStore store;
    private final UamAccess uam;
    private final AuditRecorder audit;

    public NamedPlanService(NamedPlanStore store, UamAccess uam, AuditRecorder audit) {
        this.store = store;
        this.uam = uam;
        this.audit = audit;
    }

    @Override
    public RuleScope register(String tenantId, String actorUserId, NamedPlanKind kind, RuleScope scope, String planName) {
        if (scope == null || scope.level() != ScopeLevel.PLAN) {
            return scope;
        }
        String name = planName == null || planName.isBlank() ? null : planName.trim();
        if (name != null && name.length() > NamedPlanConstants.MAX_NAME_LENGTH) {
            throw FranchiseException.invalid("The plan name can have at most " + NamedPlanConstants.MAX_NAME_LENGTH + " characters");
        }
        NamedPlan existing = store.find(tenantId, kind, scope.planCode()).orElse(null);
        if (existing != null) {
            requireApplication(existing, scope.vertical());
            if (name != null && !name.equals(existing.name())) {
                requireNameFree(tenantId, kind, name, existing.planCode());
                NamedPlan renamed = store.rename(existing.withName(name), existing.version());
                audit.record(new AuditRecorder.Change(tenantId, actorUserId, "FRANCHISE_NAMED_PLAN_RENAMED", SUBJECT, existing.id(), existing, renamed));
            }
            return scope;
        }
        if (name == null) {
            throw FranchiseException.invalid("A new named plan needs a name");
        }
        if (!uam.applicationExists(scope.vertical())) {
            throw FranchiseException.invalid("Unknown application: " + scope.vertical());
        }
        requireNameFree(tenantId, kind, name, scope.planCode());
        NamedPlan created = store.insert(new NamedPlan(UUID.randomUUID().toString(), tenantId, kind, scope.planCode(), name, scope.vertical(), 0),
                actorUserId);
        audit.record(new AuditRecorder.Change(tenantId, actorUserId, "FRANCHISE_NAMED_PLAN_CREATED", SUBJECT, created.id(), null, created));
        return scope;
    }

    @Override
    public List<NamedPlan> list(String tenantId, NamedPlanKind kind, String applicationCode) {
        return store.list(tenantId, kind, applicationCode);
    }

    @Override
    public Map<String, String> names(String tenantId, NamedPlanKind kind) {
        Map<String, String> names = new LinkedHashMap<>();
        store.list(tenantId, kind, null).forEach(plan -> names.put(plan.planCode(), plan.name()));
        return names;
    }

    @Override
    public String requirePick(String tenantId, NamedPlanKind kind, String planCode, String applicationCode) {
        if (planCode == null || planCode.isBlank()) {
            return null;
        }
        String code = planCode.trim().toUpperCase(Locale.ROOT);
        NamedPlan plan = store.find(tenantId, kind, code)
                .orElseThrow(() -> FranchiseException.invalid("Unknown " + label(kind) + ": " + code));
        requireApplication(plan, applicationCode);
        return plan.planCode();
    }

    private static void requireApplication(NamedPlan plan, String applicationCode) {
        if (applicationCode == null || !plan.applicationCode().equalsIgnoreCase(applicationCode.trim())) {
            throw FranchiseException.invalid("The plan " + plan.name() + " is for " + plan.applicationCode() + ", not for " + applicationCode);
        }
    }

    /** No other plan of the kind has this name (ignoring case). */
    private void requireNameFree(String tenantId, NamedPlanKind kind, String name, String ownCode) {
        store.findByName(tenantId, kind, name).filter(other -> !other.planCode().equals(ownCode)).ifPresent(other -> {
            throw FranchiseException.conflict("Another " + label(kind) + " is already named " + other.name());
        });
    }

    private static String label(NamedPlanKind kind) {
        return switch (kind) {
            case FEE_SCHEDULE -> "fee plan";
            case COMMISSION_PLAN -> "commission plan";
            case REFERRAL_PLAN -> "referral plan";
        };
    }
}
