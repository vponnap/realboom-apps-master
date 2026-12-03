package com.railcab.franchise.application;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import com.railcab.franchise.domain.CoreSettings;
import com.railcab.franchise.domain.OrganizationZones;
import com.railcab.franchise.domain.FranchiseException;
import com.railcab.franchise.domain.FranchiseModels.ApplicationTerms;
import com.railcab.franchise.domain.FranchiseModels.FranchisePlan;
import com.railcab.franchise.domain.FranchiseModels.PackageChoice;
import com.railcab.franchise.domain.UamAccess;
import com.railcab.franchise.domain.location.Location;
import com.railcab.franchise.domain.location.LocationStore;
import com.railcab.franchise.domain.commission.CommissionPlan.PlanLine;
import com.railcab.franchise.domain.commission.ReferralRate;
import com.railcab.franchise.domain.fee.FeeSchedule;
import com.railcab.franchise.domain.fee.FeeScheduleStore;
import com.railcab.franchise.domain.fee.FeeValueType;
import com.railcab.franchise.domain.named.PlanLinkStore;
import com.railcab.franchise.domain.named.PlanLinks;
import com.railcab.franchise.domain.packages.PackageTemplate;
import com.railcab.franchise.domain.packages.PackageTemplateStore;
import com.railcab.franchise.domain.rule.RuleScope;
import com.railcab.franchise.domain.rule.ScopeResolver;

/**
 * Works out the money rules a franchise gets for an application when it takes it. A package template links the application to the
 * named plans it picks (fee, commission, referral); a franchise opened from it follows them, and a new version of a named plan reaches
 * it from the version's start date. Explicit commission lines or a referral rate in the request still become the franchise's own
 * plans (scope FRANCHISE), which come before any linked plan. The fee is the one in the request, else the package's fee plan in force
 * today, else the fee schedule that applies to the application (vertical, then platform). The franchise, its own plans and its links
 * are created in the caller's transaction, so they exist together or not at all. Everything is checked before anything is created.
 *
 * <p>Who may do this: creating a franchise's own commission or referral plan is the commission-plan or referral-plan privilege's
 * business, so the caller must hold {@value #COMMISSION_PRIVILEGE} or {@value #REFERRAL_PRIVILEGE} for those parts; UAM answers that
 * from the roles of the caller's organization (privileges only, never role names). Linking to named plans needs no extra privilege:
 * the plans were made by someone who held it.
 */
@Component
public class FranchisePackageApplier {

    /** Privilege of the commission-plan create endpoint, required for a franchise's own commission lines. */
    public static final String COMMISSION_PRIVILEGE = "COMMISSION_PLAN_CREATE";
    /** Privilege of the referral-plan create endpoint, required for a franchise's own referral rate. */
    public static final String REFERRAL_PRIVILEGE = "REFERRAL_PLAN_CREATE";

    /** What one application gets: its checked terms, its own lines and referral (empty and null for none) and its named-plan links. */
    public record Resolved(ApplicationTerms terms, List<PlanLine> lines, ReferralRate referral, Integer maxReferralsPerMember, PlanLinks links) {

        public Resolved {
            lines = lines == null ? List.of() : List.copyOf(lines);
            links = links == null ? PlanLinks.NONE : links;
        }

        /** Terms with no own plans and no links. */
        public Resolved(ApplicationTerms terms, List<PlanLine> lines, ReferralRate referral, Integer maxReferralsPerMember) {
            this(terms, lines, referral, maxReferralsPerMember, PlanLinks.NONE);
        }

        /** True when something must be created for the application: its own plans or its links. */
        public boolean hasPlans() {
            return !lines.isEmpty() || referral != null || !links.isEmpty();
        }
    }

    private final PackageTemplateStore templates;
    private final CommissionPlanUseCase commissionPlans;
    private final ReferralPlanUseCase referralPlans;
    private static final Logger log = LoggerFactory.getLogger(FranchisePackageApplier.class);

    private final UamAccess uam;
    private final Clock clock;
    private final CoreSettings core;
    private final CommissionPlanFactory factory;
    private final FeeScheduleStore fees;
    private final RuleResolver rules;
    private final PlanLinkStore links;
    private final FranchisePlanUseCase franchisePlans;
    private final LocationStore locations;

    public FranchisePackageApplier(PackageTemplateStore templates, CommissionPlanUseCase commissionPlans, ReferralPlanUseCase referralPlans,
                                   UamAccess uam, CoreSettings core, Clock clock, FeeScheduleStore fees, RuleResolver rules, PlanLinkStore links,
                                   FranchisePlanUseCase franchisePlans, LocationStore locations) {
        this.franchisePlans = franchisePlans;
        this.locations = locations;
        this.templates = templates;
        this.commissionPlans = commissionPlans;
        this.referralPlans = referralPlans;
        this.uam = uam;
        this.clock = clock;
        this.core = core;
        this.factory = new CommissionPlanFactory(core);
        this.fees = fees;
        this.rules = rules;
        this.links = links;
    }

    /**
     * Fills what the request left out: the agent places from the template's fee plan, and the fee and its currency from the template's fee plan
     * in force today, else from the fee schedule that applies to the application. Returns the terms unchanged when they already have
     * a fee and there is no template.
     *
     * @throws FranchiseException (NOT_FOUND) for a template of no such id in the organization, (INVALID) for an inactive one, one for
     *         another application, or a percentage fee when the request gives no amount
     */
    public ApplicationTerms fillFromTemplate(String tenantId, ApplicationTerms term) {
        PackageTemplate template = template(tenantId, term);
        FranchisePlan placePlan = placeTypePlan(tenantId, term, template);
        Integer limit = term.agentLimit();
        Optional<FeeSchedule> named = namedFee(tenantId, template);
        if (limit == null && template != null) {
            limit = agentLimit(named, placePlan, scheduleFor(tenantId, term.applicationCode()));
        }
        BigDecimal fee = term.fee();
        String currency = term.currency();
        if (fee == null) {
            if (named.isEmpty() && placePlan != null) {
                // No named fee plan: the fee of the franchise plan ("Fees by place type") that applies to the franchise's place.
                fee = placePlan.fee();
                if (currency == null || currency.isBlank()) {
                    currency = placePlan.currency();
                }
            } else {
                Optional<FeeSchedule> schedule = named.isPresent() ? named : scheduleFor(tenantId, term.applicationCode());
                if (schedule.isPresent()) {
                    if (schedule.get().terms().feeType() != FeeValueType.FIXED) {
                        throw FranchiseException.invalid("The fee that applies to " + term.applicationCode()
                                + " is a percentage, so give the franchise fee amount");
                    }
                    fee = schedule.get().terms().fixedAmount();
                    if (currency == null || currency.isBlank()) {
                        currency = schedule.get().currency();
                    }
                }
            }
        }
        if (template == null && fee == term.fee()) {
            return term;
        }
        return new ApplicationTerms(term.applicationCode(), limit, fee, currency, term.packageChoice(), term.locationId());
    }

    /**
     * The money rules the checked terms stand for, validated as the plans they will become (so a failure here creates nothing).
     *
     * @throws FranchiseException (INVALID) for lines that do not add up or a bad template, (NOT_FOUND) for an unknown template
     */
    public Resolved resolve(String tenantId, ApplicationTerms term) {
        PackageChoice choice = term.packageChoice();
        if (choice == null || choice.isEmpty()) {
            return new Resolved(term, List.of(), null, null);
        }
        PackageTemplate template = template(tenantId, term);
        List<PlanLine> lines = choice.commissionLines();
        ReferralRate referral = choice.referral();
        Integer maxReferrals = referral == null ? null : choice.maxReferralsPerMember();
        if (!lines.isEmpty()) {
            factory.candidate(tenantId, "franchise-check", RuleScope.ofVertical(term.applicationCode()),
                    commissionCommand(RuleScope.ofVertical(term.applicationCode()), LocalDate.now(clock), lines), 1);
        }
        return new Resolved(term, lines, referral, maxReferrals, template == null ? PlanLinks.NONE : template.plans());
    }

    /**
     * Refuses the caller who may not create the plans that {@code resolved} stands for.
     *
     * @throws FranchiseException (FORBIDDEN) when a commission plan or a referral plan would be created and the caller lacks its privilege
     */
    public void requireAllowed(String tenantId, String actorUserId, List<Resolved> resolved) {
        if (resolved.stream().anyMatch(r -> !r.lines().isEmpty()) && !uam.holdsPrivilege(tenantId, actorUserId, COMMISSION_PRIVILEGE)) {
            throw FranchiseException.forbidden("You need the permission to create commission plans (" + COMMISSION_PRIVILEGE
                    + ") to set the commission of a franchise; open it without a commission, or ask an administrator");
        }
        if (resolved.stream().anyMatch(r -> r.referral() != null) && !uam.holdsPrivilege(tenantId, actorUserId, REFERRAL_PRIVILEGE)) {
            throw FranchiseException.forbidden("You need the permission to create referral plans (" + REFERRAL_PRIVILEGE
                    + ") to set the referral of a franchise; open it without a referral, or ask an administrator");
        }
    }

    /**
     * Creates the franchise-scope plans of one application and links it to its named plans; call inside the transaction that creates
     * the franchise or its application.
     */
    public void createPlans(String tenantId, String actorUserId, String franchiseId, Resolved resolved) {
        createPlans(tenantId, actorUserId, franchiseId, resolved, LocalDate.now(clock));
    }

    /**
     * The same, effective from {@code from}: the organization's today ({@link #organizationToday}), read before the transaction, so
     * a plan opened now covers every sale of the organization's current day from its first minute.
     */
    public void createPlans(String tenantId, String actorUserId, String franchiseId, Resolved resolved, LocalDate from) {
        String vertical = resolved.terms().applicationCode();
        RuleScope scope = RuleScope.ofFranchise(franchiseId, vertical);
        if (!resolved.lines().isEmpty()) {
            commissionPlans.create(tenantId, actorUserId, commissionCommand(scope, from, resolved.lines()));
        }
        if (resolved.referral() != null) {
            referralPlans.create(tenantId, actorUserId, new ReferralPlanUseCase.Command(scope, resolved.referral(), resolved.maxReferralsPerMember(), from, null, null));
        }
        if (!resolved.links().isEmpty()) {
            links.link(tenantId, franchiseId, vertical, resolved.links(), actorUserId);
        }
    }

    /**
     * Today in the organization's time zone (UAM), the day the booking services count a sale on (docs/TIMEZONE_CONTRACT.md). Falls
     * back to the business zone's today when UAM names no valid zone or cannot answer: the zones agree by default (Asia/Kolkata),
     * and a franchise is never refused for this. Call outside any transaction (it may ask UAM).
     */
    public LocalDate organizationToday(String tenantId) {
        try {
            return uam.organizationTimeZone(tenantId).flatMap(OrganizationZones::parse)
                    .map(zone -> LocalDate.now(clock.withZone(zone))).orElseGet(() -> LocalDate.now(clock));
        } catch (RuntimeException e) {
            log.warn("franchise.organization-zone.unavailable tenant={} reason={}", tenantId, e.getMessage());
            return LocalDate.now(clock);
        }
    }

    private static CommissionPlanUseCase.Command commissionCommand(RuleScope scope, LocalDate from, List<PlanLine> lines) {
        return new CommissionPlanUseCase.Command(scope, from, null, null, null, null, null, null, null, null, null, lines, null);
    }

    /**
     * The agent places a franchise opened from a package starts with: the "most agents" of the package's named fee plan, else the agent
     * limit of the franchise plan for the place, else that of the fee schedule that applies to the application, else the platform's
     * agent cap default (what a fee schedule row gets when it names none).
     */
    private int agentLimit(Optional<FeeSchedule> namedFee, FranchisePlan placePlan, Optional<FeeSchedule> schedule) {
        if (namedFee.isPresent() && namedFee.get().maxAgents() != null) {
            return namedFee.get().maxAgents();
        }
        if (placePlan != null) {
            return placePlan.agentLimit();
        }
        return schedule.map(FeeSchedule::maxAgents).orElse(core.agentCapDefault());
    }

    /** The template's named fee plan in force today, or empty when it picks none (or none is in force). */
    private Optional<FeeSchedule> namedFee(String tenantId, PackageTemplate template) {
        String planCode = template == null ? null : template.plans().feePlanCode();
        if (planCode == null) {
            return Optional.empty();
        }
        return fees.findEffective(tenantId, RuleScope.ofPlan(planCode, template.applicationCode()), LocalDate.now(clock));
    }

    /** The fee schedule that applies to the application (vertical, then platform) today. */
    private Optional<FeeSchedule> scheduleFor(String tenantId, String applicationCode) {
        if (applicationCode == null || applicationCode.isBlank()) {
            return Optional.empty();
        }
        return rules.feeSchedule(tenantId, null, null, applicationCode.trim(), LocalDate.now(clock)).map(ScopeResolver.Resolved::rule);
    }

    /**
     * The franchise plan ("Fees by place type") that applies to the franchise's place when the package is for one type of place, else
     * null. The place must be of the package's type. When no franchise plan covers the place, null: the package's own agent places and
     * the fee schedule are used.
     *
     * @throws FranchiseException (INVALID) when the package is for a type of place and the terms name no place, an unknown place or a
     *         place of another type
     */
    private FranchisePlan placeTypePlan(String tenantId, ApplicationTerms term, PackageTemplate template) {
        if (template == null || template.placeType() == null) {
            return null;
        }
        String locationId = term.locationId() == null ? "" : term.locationId().trim();
        if (locationId.isEmpty()) {
            throw FranchiseException.invalid("The package " + template.name() + " is for a " + template.placeType().name().toLowerCase(Locale.ROOT)
                    + ", so choose the place the franchise covers");
        }
        Location place = locations.find(locationId).orElseThrow(() -> FranchiseException.invalid("Unknown place: " + locationId));
        if (place.type() != template.placeType()) {
            throw FranchiseException.invalid("The package " + template.name() + " is for a " + template.placeType().name().toLowerCase(Locale.ROOT)
                    + ", but " + place.name() + " is a " + place.type().name().toLowerCase(Locale.ROOT));
        }
        try {
            return franchisePlans.resolve(tenantId, template.applicationCode(), place.id()).plan();
        } catch (FranchiseException e) {
            if (e.kind() != FranchiseException.Kind.NOT_FOUND) {
                throw e;
            }
            return null;
        }
    }

    /** The template the request names (checked), or null when it names none. */
    private PackageTemplate template(String tenantId, ApplicationTerms term) {
        PackageChoice choice = term.packageChoice();
        if (choice == null || choice.templateId() == null || choice.templateId().isBlank()) {
            return null;
        }
        PackageTemplate template = templates.find(tenantId, choice.templateId().trim())
                .orElseThrow(() -> FranchiseException.notFound("Package template not found: " + choice.templateId()));
        if (!template.active()) {
            throw FranchiseException.invalid("The package " + template.name() + " is switched off");
        }
        if (term.applicationCode() == null || !template.applicationCode().equalsIgnoreCase(term.applicationCode().trim())) {
            throw FranchiseException.invalid("The package " + template.name() + " is for " + template.applicationCode() + ", not for " + term.applicationCode());
        }
        return template;
    }
}
