package com.railcab.franchise.application;

import java.util.Locale;
import java.util.UUID;

import org.springframework.stereotype.Service;

import com.railcab.franchise.domain.FranchiseException;
import com.railcab.franchise.domain.Paging;
import com.railcab.franchise.domain.UamAccess;
import com.railcab.franchise.domain.audit.AuditRecorder;
import com.railcab.franchise.domain.location.LocationType;
import com.railcab.franchise.domain.named.NamedPlanKind;
import com.railcab.franchise.domain.named.PlanLinks;
import com.railcab.franchise.domain.packages.PackageTemplate;
import com.railcab.franchise.domain.packages.PackageTemplateStore;

/**
 * Keeps the package templates. The named plans a template picks are checked against the catalogue (each must exist and be for the
 * template's application). Every change is audited with its before and after.
 */
@Service
public class PackageTemplateService implements PackageTemplateUseCase {

    private static final String SUBJECT = "FRANCHISE_PACKAGE_TEMPLATE";
    private static final int MAX_NAME_LENGTH = 120;
    private static final int MAX_DESCRIPTION_LENGTH = 500;

    private final PackageTemplateStore store;
    private final UamAccess uam;
    private final NamedPlanUseCase namedPlans;
    private final AuditRecorder audit;

    public PackageTemplateService(PackageTemplateStore store, UamAccess uam, NamedPlanUseCase namedPlans, AuditRecorder audit) {
        this.store = store;
        this.uam = uam;
        this.namedPlans = namedPlans;
        this.audit = audit;
    }

    @Override
    public PackageTemplate create(String tenantId, String actorUserId, Command command) {
        boolean active = command.active() == null || command.active();
        PackageTemplate saved = store.insert(candidate(tenantId, UUID.randomUUID().toString(), command, active, 0), actorUserId);
        audit.record(new AuditRecorder.Change(tenantId, actorUserId, "FRANCHISE_PACKAGE_TEMPLATE_CREATED", SUBJECT, saved.id(), null, saved));
        return saved;
    }

    @Override
    public PackageTemplate update(String tenantId, String actorUserId, String id, Command command) {
        long expected = RuleInputs.requireVersion(command.version());
        PackageTemplate existing = get(tenantId, id);
        boolean active = command.active() == null ? existing.active() : command.active();
        PackageTemplate saved = store.update(candidate(tenantId, id, command, active, existing.version()), expected);
        String action = existing.active() == saved.active() ? "FRANCHISE_PACKAGE_TEMPLATE_UPDATED"
                : saved.active() ? "FRANCHISE_PACKAGE_TEMPLATE_ACTIVATED" : "FRANCHISE_PACKAGE_TEMPLATE_DEACTIVATED";
        audit.record(new AuditRecorder.Change(tenantId, actorUserId, action, SUBJECT, id, existing, saved));
        return saved;
    }

    @Override
    public PackageTemplate get(String tenantId, String id) {
        return store.find(tenantId, id).orElseThrow(() -> FranchiseException.notFound("Package template not found: " + id));
    }

    @Override
    public Paging.Result<PackageTemplate> list(String tenantId, PackageTemplateStore.Filter filter, Paging.Query page) {
        return store.list(tenantId, filter, page);
    }

    private PackageTemplate candidate(String tenantId, String id, Command c, boolean active, long version) {
        String name = requireText(c.name(), "The package name");
        if (name.length() > MAX_NAME_LENGTH) {
            throw FranchiseException.invalid("The package name can have at most " + MAX_NAME_LENGTH + " characters");
        }
        String description = c.description() == null || c.description().isBlank() ? null : c.description().trim();
        if (description != null && description.length() > MAX_DESCRIPTION_LENGTH) {
            throw FranchiseException.invalid("The description can have at most " + MAX_DESCRIPTION_LENGTH + " characters");
        }
        String application = requireText(c.applicationCode(), "The application").toUpperCase(Locale.ROOT);
        if (!uam.applicationExists(application)) {
            throw FranchiseException.invalid("Unknown application: " + application);
        }
        LocationType placeType = c.placeType() == null || c.placeType().isBlank() ? null
                : LocationType.parse(c.placeType()).orElseThrow(() -> FranchiseException.invalid("Unknown place type: " + c.placeType()));
        PlanLinks plans = new PlanLinks(namedPlans.requirePick(tenantId, NamedPlanKind.FEE_SCHEDULE, c.feePlanCode(), application),
                namedPlans.requirePick(tenantId, NamedPlanKind.COMMISSION_PLAN, c.commissionPlanCode(), application),
                namedPlans.requirePick(tenantId, NamedPlanKind.REFERRAL_PLAN, c.referralPlanCode(), application));
        return new PackageTemplate(id, tenantId, name, application, description, active, placeType, plans, version);
    }

    private static String requireText(String value, String what) {
        if (value == null || value.isBlank()) {
            throw FranchiseException.invalid(what + " is required");
        }
        return value.trim();
    }
}
