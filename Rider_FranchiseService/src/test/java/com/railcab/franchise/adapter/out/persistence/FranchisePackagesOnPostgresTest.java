package com.railcab.franchise.adapter.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;

import com.railcab.franchise.application.CommissionPlanService;
import com.railcab.franchise.application.CommissionPlanUseCase;
import com.railcab.franchise.application.FeeScheduleService;
import com.railcab.franchise.application.FeeScheduleUseCase;
import com.railcab.franchise.application.FranchisePackageApplier;
import com.railcab.franchise.application.FranchiseService;
import com.railcab.franchise.application.NamedPlanService;
import com.railcab.franchise.application.PackageTemplateService;
import com.railcab.franchise.application.PackageTemplateUseCase;
import com.railcab.franchise.application.ReferralPlanService;
import com.railcab.franchise.application.ReferralPlanUseCase;
import com.railcab.franchise.application.RuleResolveService;
import com.railcab.franchise.application.RuleResolveUseCase;
import com.railcab.franchise.application.RuleResolveUseCase.Resolution;
import com.railcab.franchise.application.RuleResolver;
import com.railcab.franchise.domain.FranchiseException;
import com.railcab.franchise.domain.FranchiseException.Kind;
import com.railcab.franchise.domain.FranchiseModels.AddAgentCommand;
import com.railcab.franchise.domain.FranchiseModels.ApplicationTerms;
import com.railcab.franchise.domain.FranchiseModels.CreateFranchiseCommand;
import com.railcab.franchise.domain.FranchiseModels.FranchiseView;
import com.railcab.franchise.domain.FranchiseModels.PackageChoice;
import com.railcab.franchise.domain.FranchiseSettings;
import com.railcab.franchise.domain.Paging;
import com.railcab.franchise.domain.commission.CommissionParty;
import com.railcab.franchise.domain.commission.CommissionPlan;
import com.railcab.franchise.domain.commission.CommissionPlan.PlanLine;
import com.railcab.franchise.domain.commission.ReferralRate;
import com.railcab.franchise.domain.fee.FeeSchedule;
import com.railcab.franchise.domain.fee.FeeTermsDraft;
import com.railcab.franchise.domain.fee.FeeValueType;
import com.railcab.franchise.domain.fee.GstTreatment;
import com.railcab.franchise.domain.fee.PercentageBase;
import com.railcab.franchise.domain.named.NamedPlan;
import com.railcab.franchise.domain.named.NamedPlanCodes;
import com.railcab.franchise.domain.named.NamedPlanKind;
import com.railcab.franchise.domain.named.PlanLinks;
import com.railcab.franchise.domain.packages.PackageTemplate;
import com.railcab.franchise.domain.packages.PackageTemplateStore;
import com.railcab.franchise.domain.referral.ReferralPlan;
import com.railcab.franchise.domain.rule.RuleScope;
import com.railcab.franchise.domain.rule.ScopeLevel;
import com.railcab.franchise.support.FakeUamAccess;
import com.railcab.franchise.support.PostgresTestDatabase;
import com.railcab.franchise.support.RecordingAudit;
import com.railcab.franchise.support.TestSettings;

/**
 * Named plans, package templates and the money rules a franchise follows when it takes an application, on a real PostgreSQL with a
 * fake Rider_UAM: the named-plan catalogue (created on first use, renamed, names unique), template CRUD and organization isolation,
 * what a template may pick, opening with a template (the franchise is LINKED to the picked plans, and a new version of a named plan
 * reaches it), the precedence franchise > linked plan > vertical, the fee taken from the fee plan or the fee schedule that applies,
 * atomicity (a failure creates nothing), the caller's privilege, and the refusal for an unsubscribed organization.
 */
class FranchisePackagesOnPostgresTest {
    private static final String A = "org-a";
    private static final String B = "org-b";
    private static final String ADMIN = "admin-1";
    private static final String MATRI = "MATRIMONY";
    private static final String RIDE = "RIDE";
    private static final LocalDate TODAY = LocalDate.parse("2026-10-31");

    private PostgresTestDatabase db;
    private JdbcFranchiseStore franchiseStore;
    private JdbcCommissionPlanStore planStore;
    private JdbcReferralPlanStore referralStore;
    private JdbcFeeScheduleStore feeStore;
    private JdbcPackageTemplateStore templateStore;
    private JdbcPlanLinkStore linkStore;
    private JdbcLocationStore locationStore;
    private com.railcab.franchise.application.FranchisePlanService planService;
    private FakeUamAccess uam;
    private RecordingAudit audit;
    private NamedPlanService namedPlans;
    private CommissionPlanService commissionPlans;
    private ReferralPlanService referralPlans;
    private FeeScheduleService fees;
    private RuleResolver resolver;
    private PackageTemplateService templates;
    private FranchiseService service;
    private RuleResolveService resolve;

    @BeforeEach
    void setUp() {
        db = PostgresTestDatabase.fresh();
        var clock = PostgresTestDatabase.CLOCK;
        var core = TestSettings.core();
        var settings = new FranchiseSettings("RBM", 5, "FRANCHISE_OWNER", "FRANCHISE_AGENT", "INR");
        franchiseStore = new JdbcFranchiseStore(db.jdbc(), clock);
        planStore = new JdbcCommissionPlanStore(db.jdbc(), db.transaction(), clock);
        referralStore = new JdbcReferralPlanStore(db.jdbc(), db.transaction(), clock);
        feeStore = new JdbcFeeScheduleStore(db.jdbc(), db.transaction(), clock);
        templateStore = new JdbcPackageTemplateStore(db.jdbc(), clock);
        linkStore = new JdbcPlanLinkStore(db.jdbc(), clock);
        uam = new FakeUamAccess();
        audit = new RecordingAudit();
        locationStore = new JdbcLocationStore(db.jdbc(), db.transaction(), clock);
        planService = new com.railcab.franchise.application.FranchisePlanService(new JdbcFranchisePlanStore(db.jdbc(), clock), locationStore, uam,
                settings, audit);
        namedPlans = new NamedPlanService(new JdbcNamedPlanStore(db.jdbc(), clock), uam, audit);
        commissionPlans = new CommissionPlanService(planStore, franchiseStore, core, audit, clock);
        referralPlans = new ReferralPlanService(referralStore, franchiseStore, audit, clock);
        fees = new FeeScheduleService(feeStore, franchiseStore, core, settings, audit, clock);
        resolver = new RuleResolver(feeStore, planStore, referralStore, new JdbcPayoutRuleStore(db.jdbc(), db.transaction(), clock), linkStore);
        templates = new PackageTemplateService(templateStore, uam, namedPlans, audit);
        service = new FranchiseService(franchiseStore, uam, settings, db.transaction(), new NoMail(),
                new io.micrometer.core.instrument.simple.SimpleMeterRegistry(), applier(referralPlans));
        resolve = new RuleResolveService(resolver, clock);
        // The administrator may create commission and referral plans unless a test says otherwise.
        uam.privileges.add(ADMIN + ":COMMISSION_PLAN_CREATE");
        uam.privileges.add(ADMIN + ":REFERRAL_PLAN_CREATE");
    }

    private FranchisePackageApplier applier(ReferralPlanUseCase referrals) {
        return new FranchisePackageApplier(templateStore, commissionPlans, referrals, uam, TestSettings.core(), PostgresTestDatabase.CLOCK, feeStore,
                resolver, linkStore, planService, locationStore);
    }

    /** No mail is sent in these tests. */
    private static final class NoMail implements com.railcab.franchise.domain.FranchiseNotifier {
        @Override
        public void welcome(com.railcab.franchise.domain.FranchiseModels.FranchiseWelcome welcome) {
        }

        @Override
        public boolean moreAgentsRequested(com.railcab.franchise.domain.FranchiseModels.MoreAgentsRequest request) {
            return true;
        }
    }

    // ---- helpers ----

    private static List<PlanLine> lines(int agentBp, int platformBp) {
        return List.of(new PlanLine(CommissionParty.AGENT, agentBp), new PlanLine(CommissionParty.PLATFORM, platformBp),
                new PlanLine(CommissionParty.OWNER, 10000 - agentBp - platformBp));
    }

    private static FeeTermsDraft fixedFee(String amount) {
        return new FeeTermsDraft(FeeValueType.FIXED, new BigDecimal(amount), null, null, null, null, GstTreatment.INCLUSIVE, null);
    }

    private static CommissionPlanUseCase.Command commission(RuleScope scope, LocalDate from, LocalDate to, List<PlanLine> lines) {
        return new CommissionPlanUseCase.Command(scope, from, to, null, null, null, null, null, null, null, null, lines, null);
    }

    /** A named plan's scope, registered in the catalogue under {@code name}. */
    private RuleScope named(String tenant, NamedPlanKind kind, String name, String app) {
        return namedPlans.register(tenant, ADMIN, kind, RuleScope.ofPlan(NamedPlanCodes.codeOf(null, name), app), name);
    }

    private String namedCommission(String tenant, String name, String app, List<PlanLine> lines) {
        RuleScope scope = named(tenant, NamedPlanKind.COMMISSION_PLAN, name, app);
        commissionPlans.create(tenant, ADMIN, commission(scope, TODAY, null, lines));
        return scope.planCode();
    }

    private String namedReferral(String tenant, String name, String app, ReferralRate rate) {
        RuleScope scope = named(tenant, NamedPlanKind.REFERRAL_PLAN, name, app);
        referralPlans.create(tenant, ADMIN, new ReferralPlanUseCase.Command(scope, rate, null, TODAY, null, null));
        return scope.planCode();
    }

    private String namedFee(String tenant, String name, String app, FeeTermsDraft terms) {
        RuleScope scope = named(tenant, NamedPlanKind.FEE_SCHEDULE, name, app);
        fees.create(tenant, ADMIN, new FeeScheduleUseCase.Command(scope, terms, null, null, null, TODAY, null, null));
        return scope.planCode();
    }

    private PackageTemplateUseCase.Command template(String name, String app, String fee, String commission, String referral, Boolean active, Long version) {
        return new PackageTemplateUseCase.Command(name, app, "starter", fee, commission, referral, active, version);
    }

    private PackageTemplate makeTemplate(String tenant, String name, String app, String fee, String commission, String referral) {
        return templates.create(tenant, ADMIN, template(name, app, fee, commission, referral, null, null));
    }

    private FranchiseView open(String tenant, ApplicationTerms... terms) {
        return service.create(tenant, ADMIN, new CreateFranchiseCommand(List.of(terms), null, "owner@x.co", "Owner", "9999"));
    }

    private static ApplicationTerms withChoice(String app, Integer places, String fee, PackageChoice choice) {
        return new ApplicationTerms(app, places, fee == null ? null : new BigDecimal(fee), null, choice);
    }

    private static PackageChoice from(PackageTemplate template) {
        return new PackageChoice(template.id(), null, null, null);
    }

    private Resolution resolved(String tenant, RuleResolveUseCase.Kind kind, String franchiseId, String app, LocalDate day) {
        return resolve.resolve(tenant, kind, franchiseId, null, app, day);
    }

    private static FranchiseException refused(Runnable action) {
        return (FranchiseException) org.junit.jupiter.api.Assertions.assertThrows(FranchiseException.class, action::run);
    }

    private long count(String sql) {
        return db.jdbc().queryForObject(sql, new MapSqlParameterSource(), Long.class);
    }

    // ---- the named-plan catalogue ----

    @Test
    void aNamedPlanIsCreatedOnFirstUseRenamedLaterAndListedPerApplication() {
        RuleScope gold = named(A, NamedPlanKind.COMMISSION_PLAN, "Gold commission", MATRI);
        named(A, NamedPlanKind.COMMISSION_PLAN, "Ride basic", RIDE);

        assertThat(gold).isEqualTo(RuleScope.ofPlan("GOLD_COMMISSION", MATRI));
        assertThat(audit.actions()).contains("FRANCHISE_NAMED_PLAN_CREATED");
        assertThat(namedPlans.list(A, NamedPlanKind.COMMISSION_PLAN, MATRI)).extracting(NamedPlan::name).containsExactly("Gold commission");
        assertThat(namedPlans.list(A, NamedPlanKind.COMMISSION_PLAN, null)).hasSize(2);
        assertThat(namedPlans.list(A, NamedPlanKind.REFERRAL_PLAN, null)).as("kinds are separate").isEmpty();

        // using the code again with another name renames the plan; without a name it is left alone
        namedPlans.register(A, ADMIN, NamedPlanKind.COMMISSION_PLAN, gold, "Gold commission 2026");
        namedPlans.register(A, ADMIN, NamedPlanKind.COMMISSION_PLAN, gold, null);
        assertThat(namedPlans.names(A, NamedPlanKind.COMMISSION_PLAN)).containsEntry("GOLD_COMMISSION", "Gold commission 2026");
        assertThat(audit.actions()).contains("FRANCHISE_NAMED_PLAN_RENAMED");

        // every other scope passes through untouched and creates nothing
        assertThat(namedPlans.register(A, ADMIN, NamedPlanKind.COMMISSION_PLAN, RuleScope.ofVertical(MATRI), "ignored"))
                .isEqualTo(RuleScope.ofVertical(MATRI));
        assertThat(namedPlans.list(A, NamedPlanKind.COMMISSION_PLAN, null)).hasSize(2);
    }

    @Test
    void aNamedPlanNeedsANameAKnownApplicationAFreeNameAndItsOwnApplication() {
        RuleScope gold = named(A, NamedPlanKind.COMMISSION_PLAN, "Gold", MATRI);

        assertThat(refused(() -> namedPlans.register(A, ADMIN, NamedPlanKind.COMMISSION_PLAN, RuleScope.ofPlan("SILVER", MATRI), " ")).getMessage())
                .contains("needs a name");
        assertThat(refused(() -> named(A, NamedPlanKind.COMMISSION_PLAN, "Gold x", "NOPE")).getMessage()).contains("Unknown application");
        FranchiseException taken = refused(() -> namedPlans.register(A, ADMIN, NamedPlanKind.COMMISSION_PLAN, RuleScope.ofPlan("OTHER", MATRI), "gold"));
        assertThat(taken.kind()).isEqualTo(Kind.CONFLICT);
        assertThat(refused(() -> namedPlans.register(A, ADMIN, NamedPlanKind.COMMISSION_PLAN, RuleScope.ofPlan(gold.planCode(), RIDE), null)).getMessage())
                .contains("is for MATRIMONY");
        assertThat(refused(() -> namedPlans.register(A, ADMIN, NamedPlanKind.COMMISSION_PLAN, gold, "x".repeat(121))).getMessage()).contains("120");

        // another organization has its own catalogue: the same name is free there and A's plans are invisible
        assertThat(named(B, NamedPlanKind.COMMISSION_PLAN, "Gold", MATRI)).isEqualTo(gold);
        assertThat(namedPlans.list(B, NamedPlanKind.COMMISSION_PLAN, null)).hasSize(1);
        assertThat(namedPlans.names(B, NamedPlanKind.REFERRAL_PLAN)).isEmpty();
    }

    @Test
    void namedPlanRulesAreVersionedPerPlanAndPayoutRulesCannotBeNamedPlans() {
        RuleScope gold = named(A, NamedPlanKind.COMMISSION_PLAN, "Gold", MATRI);
        commissionPlans.create(A, ADMIN, commission(gold, TODAY, TODAY.plusDays(29), lines(1500, 1000)));
        commissionPlans.create(A, ADMIN, commission(gold, TODAY.plusDays(30), null, lines(2000, 1000)));

        assertThat(planStore.findEffective(A, gold, TODAY).orElseThrow().version()).isEqualTo(1);
        assertThat(planStore.findEffective(A, gold, TODAY.plusDays(30)).orElseThrow().version()).isEqualTo(2);
        assertThat(refused(() -> commissionPlans.create(A, ADMIN, commission(gold, TODAY.plusDays(10), null, lines(1, 1)))).kind())
                .as("periods of one named plan never overlap").isEqualTo(Kind.CONFLICT);
        assertThat(count("select count(*) from commission_plan where scope_level = 'PLAN' and plan_code = 'GOLD'")).isEqualTo(2);
    }

    // ---- templates: CRUD, locking, names, tenant isolation ----

    @Test
    void aTemplateIsSavedReadBackListedFilteredAndChangedWithItsVersion() {
        String gold = namedCommission(A, "Gold", MATRI, lines(1500, 1000));
        String referral = namedReferral(A, "Referral 2%", MATRI, ReferralRate.percentage(200));
        String fee = namedFee(A, "Starter fee", MATRI, fixedFee("100000"));
        PackageTemplate saved = makeTemplate(A, "Matrimony starter", MATRI, fee, gold, referral);
        makeTemplate(A, "Ride starter", RIDE, null, null, null);

        PackageTemplate read = templates.get(A, saved.id());
        assertThat(read.plans()).isEqualTo(new PlanLinks("STARTER_FEE", "GOLD", "REFERRAL_2"));
        assertThat(read.placeType()).as("a package for any place").isNull();
        assertThat(read.active()).isTrue();
        assertThat(templates.list(A, new PackageTemplateStore.Filter(MATRI, null, null), new Paging.Query(0, 20)).items()).hasSize(1);
        assertThat(templates.list(A, new PackageTemplateStore.Filter(null, null, "STARTER"), new Paging.Query(0, 20)).items()).hasSize(2);

        PackageTemplate changed = templates.update(A, ADMIN, saved.id(), template("Matrimony starter", MATRI, fee, null, " ", null, saved.version()));
        assertThat(changed.plans()).as("a blank pick means: the rules that apply").isEqualTo(new PlanLinks("STARTER_FEE", null, null));
        assertThat(changed.version()).isEqualTo(saved.version() + 1);
        assertThat(refused(() -> templates.update(A, ADMIN, saved.id(), template("Matrimony starter", MATRI, null, null, null, null, saved.version()))).kind())
                .as("a stale version").isEqualTo(Kind.CONFLICT);
        assertThat(audit.actions()).contains("FRANCHISE_PACKAGE_TEMPLATE_CREATED", "FRANCHISE_PACKAGE_TEMPLATE_UPDATED");
    }

    @Test
    void aTemplatePicksOnlyKnownPlansOfItsOwnApplicationAndOrganization() {
        String gold = namedCommission(A, "Gold", MATRI, lines(1500, 1000));
        String rideFee = namedFee(A, "Ride fee", RIDE, fixedFee("10"));
        String otherOrg = namedCommission(B, "B only", MATRI, lines(1000, 1000));

        assertThat(refused(() -> makeTemplate(A, "x", MATRI, null, "NOPE", null)).getMessage()).contains("Unknown commission plan: NOPE");
        assertThat(refused(() -> makeTemplate(A, "x", MATRI, rideFee, null, null)).getMessage()).contains("is for RIDE");
        assertThat(refused(() -> makeTemplate(A, "x", MATRI, null, otherOrg, null)).getMessage()).as("another organization's plan is unknown here")
                .contains("Unknown commission plan");
        assertThat(refused(() -> makeTemplate(A, "x", MATRI, null, null, gold)).getMessage()).as("a commission plan is not a referral plan")
                .contains("Unknown referral plan");
        assertThat(count("select count(*) from franchise_package_template")).isZero();
    }

    @Test
    void namesAreUniquePerOrganizationAndAnotherOrganizationCannotSeeOrUseATemplate() {
        PackageTemplate mine = makeTemplate(A, "Starter", MATRI, null, null, null);

        assertThat(refused(() -> makeTemplate(A, "starter", RIDE, null, null, null)).kind()).isEqualTo(Kind.CONFLICT);
        assertThat(makeTemplate(B, "Starter", MATRI, null, null, null).tenantId()).isEqualTo(B);
        assertThat(refused(() -> templates.get(B, mine.id())).kind()).isEqualTo(Kind.NOT_FOUND);
        assertThat(refused(() -> templates.update(B, ADMIN, mine.id(), template("Starter", MATRI, null, null, null, null, 0L))).kind())
                .isEqualTo(Kind.NOT_FOUND);
        assertThat(refused(() -> open(B, withChoice(MATRI, null, "1", from(mine)))).kind()).isEqualTo(Kind.NOT_FOUND);
    }

    @Test
    void aTemplateIsSwitchedOffAndOnThroughUpdateAndAnAuditActionNamesIt() {
        PackageTemplate saved = makeTemplate(A, "Starter", MATRI, null, null, null);

        PackageTemplate off = templates.update(A, ADMIN, saved.id(), template("Starter", MATRI, null, null, null, false, saved.version()));
        PackageTemplate on = templates.update(A, ADMIN, saved.id(), template("Starter", MATRI, null, null, null, true, off.version()));

        assertThat(off.active()).isFalse();
        assertThat(on.active()).isTrue();
        assertThat(audit.actions()).contains("FRANCHISE_PACKAGE_TEMPLATE_DEACTIVATED", "FRANCHISE_PACKAGE_TEMPLATE_ACTIVATED");
    }

    // ---- opening a franchise from a template: links, not copies ----

    @Test
    void openingFromATemplateLinksTheFranchiseToItsPlansAndANewVersionOfAPlanReachesIt() {
        RuleScope gold = named(A, NamedPlanKind.COMMISSION_PLAN, "Gold", MATRI);
        commissionPlans.create(A, ADMIN, commission(gold, TODAY, TODAY.plusDays(29), lines(1500, 1000)));
        String referral = namedReferral(A, "Referral 2%", MATRI, ReferralRate.percentage(200));
        String fee = namedFee(A, "Starter fee", MATRI, fixedFee("100000"));
        PackageTemplate matri = makeTemplate(A, "Matrimony starter", MATRI, fee, gold.planCode(), referral);

        FranchiseView franchise = open(A, withChoice(MATRI, null, null, from(matri)));

        var application = franchise.application(MATRI).orElseThrow();
        assertThat(application.agentLimit()).as("places from the template's fee plan (the platform default of 20 when the plan names none)").isEqualTo(20);
        assertThat(application.fee()).as("fee from the template's fee plan").isEqualByComparingTo("100000.00");
        assertThat(application.currency()).isEqualTo("INR");
        assertThat(linkStore.find(A, franchise.unitId(), MATRI)).isEqualTo(new PlanLinks("STARTER_FEE", "GOLD", "REFERRAL_2"));
        assertThat(count("select count(*) from commission_plan where scope_level = 'FRANCHISE'")).as("nothing is copied").isZero();
        assertThat(count("select count(*) from referral_plan where scope_level = 'FRANCHISE'")).isZero();

        Resolution commissionToday = resolved(A, RuleResolveUseCase.Kind.COMMISSION_PLAN, franchise.unitId(), MATRI, TODAY);
        assertThat(commissionToday.scope()).isEqualTo(gold);
        assertThat(((CommissionPlan) commissionToday.rule()).lines()).containsExactlyInAnyOrderElementsOf(lines(1500, 1000));
        assertThat(((ReferralPlan) resolved(A, RuleResolveUseCase.Kind.REFERRAL_PLAN, franchise.unitId(), MATRI, TODAY).rule()).rate())
                .isEqualTo(ReferralRate.percentage(200));
        assertThat(((FeeSchedule) resolved(A, RuleResolveUseCase.Kind.FEE_SCHEDULE, franchise.unitId(), MATRI, TODAY).rule()).scope().planCode())
                .isEqualTo("STARTER_FEE");

        // a new version of the named plan reaches the franchise from its start date, without touching the franchise
        commissionPlans.create(A, ADMIN, commission(gold, TODAY.plusDays(30), null, lines(2000, 1000)));
        CommissionPlan later = (CommissionPlan) resolved(A, RuleResolveUseCase.Kind.COMMISSION_PLAN, franchise.unitId(), MATRI, TODAY.plusDays(30)).rule();
        assertThat(later.version()).isEqualTo(2);
        assertThat(later.lines()).containsExactlyInAnyOrderElementsOf(lines(2000, 1000));
        // changing the template afterwards leaves the franchise's links alone
        templates.update(A, ADMIN, matri.id(), template("Matrimony starter", MATRI, null, null, null, null, matri.version()));
        assertThat(linkStore.find(A, franchise.unitId(), MATRI).commissionPlanCode()).isEqualTo("GOLD");
    }

    @Test
    void theFranchiseOwnRulesComeFirstThenItsLinkedPlanThenTheVertical() {
        String gold = namedCommission(A, "Gold", MATRI, lines(1500, 1000));
        commissionPlans.create(A, ADMIN, commission(RuleScope.ofVertical(MATRI), TODAY, null, lines(500, 500)));
        PackageTemplate matri = makeTemplate(A, "Matrimony starter", MATRI, null, gold, null);

        FranchiseView linked = service.create(A, ADMIN, new CreateFranchiseCommand(List.of(withChoice(MATRI, null, "1", from(matri))), null, "l@x.co", "L", "9000000001"));
        FranchiseView own = service.create(A, ADMIN, new CreateFranchiseCommand(List.of(withChoice(MATRI, null, "1",
                new PackageChoice(matri.id(), lines(3000, 1000), null, null))), null, "o@x.co", "O", "9000000002"));
        FranchiseView plain = service.create(A, ADMIN, new CreateFranchiseCommand(List.of(withChoice(MATRI, 3, "1", null)), null, "p@x.co", "P", "9000000003"));

        assertThat(resolved(A, RuleResolveUseCase.Kind.COMMISSION_PLAN, linked.unitId(), MATRI, TODAY).scope().level()).isEqualTo(ScopeLevel.PLAN);
        assertThat(resolved(A, RuleResolveUseCase.Kind.COMMISSION_PLAN, own.unitId(), MATRI, TODAY).scope().level())
                .as("explicit lines become the franchise's own plan, which beats the linked one").isEqualTo(ScopeLevel.FRANCHISE);
        assertThat(resolved(A, RuleResolveUseCase.Kind.COMMISSION_PLAN, plain.unitId(), MATRI, TODAY).scope().level())
                .as("no link: the vertical plan").isEqualTo(ScopeLevel.VERTICAL);
        assertThat(resolved(A, RuleResolveUseCase.Kind.COMMISSION_PLAN, null, MATRI, TODAY).scope().level())
                .as("no franchise: no link is looked for").isEqualTo(ScopeLevel.VERTICAL);
    }

    @Test
    void anApplicationAddedLaterIsLinkedInTheSameWay() {
        String rideGold = namedCommission(A, "Ride gold", RIDE, lines(1000, 1000));
        PackageTemplate ride = makeTemplate(A, "Ride starter", RIDE, null, rideGold, null);
        FranchiseView franchise = open(A, withChoice(MATRI, 5, "1000", null));

        service.addApplication(A, ADMIN, franchise.unitId(), withChoice(RIDE, null, "50", from(ride)));

        assertThat(linkStore.find(A, franchise.unitId(), RIDE)).isEqualTo(new PlanLinks(null, "RIDE_GOLD", null));
        assertThat(linkStore.find(A, franchise.unitId(), MATRI)).isEqualTo(PlanLinks.NONE);
        assertThat(resolved(A, RuleResolveUseCase.Kind.COMMISSION_PLAN, franchise.unitId(), RIDE, TODAY).scope()).isEqualTo(RuleScope.ofPlan("RIDE_GOLD", RIDE));
    }

    @Test
    void anotherOrganizationNeverFollowsALinkOrAPlanOfThisOne() {
        String gold = namedCommission(A, "Gold", MATRI, lines(1500, 1000));
        FranchiseView franchise = open(A, withChoice(MATRI, null, "1", from(makeTemplate(A, "Starter", MATRI, null, gold, null))));
        commissionPlans.create(B, ADMIN, commission(RuleScope.ofVertical(MATRI), TODAY, null, lines(100, 100)));

        assertThat(linkStore.find(B, franchise.unitId(), MATRI)).isEqualTo(PlanLinks.NONE);
        assertThat(resolved(B, RuleResolveUseCase.Kind.COMMISSION_PLAN, franchise.unitId(), MATRI, TODAY).scope().level()).isEqualTo(ScopeLevel.VERTICAL);
    }

    // ---- the fee of a new application ----

    @Test
    void withoutAFeeTheFeeScheduleThatAppliesGivesItAndAPercentageFeeNeedsAnAmount() {
        fees.create(A, ADMIN, new FeeScheduleUseCase.Command(RuleScope.ofVertical(MATRI), fixedFee("750"), null, null, null, TODAY, null, null));
        fees.create(A, ADMIN, new FeeScheduleUseCase.Command(RuleScope.ofVertical(RIDE), new FeeTermsDraft(FeeValueType.PERCENTAGE, null, 500,
                PercentageBase.GROSS_SUBSCRIPTION, null, null, GstTreatment.NOT_APPLICABLE, null), null, null, null, TODAY, null, null));

        assertThat(open(A, withChoice(MATRI, 3, null, null)).application(MATRI).orElseThrow().fee()).isEqualByComparingTo("750.00");
        assertThat(refused(() -> service.create(A, ADMIN, new CreateFranchiseCommand(List.of(withChoice(RIDE, 3, null, null)), null, "r@x.co", "R",
                "9000000004"))).getMessage()).contains("percentage").contains("fee amount");
        assertThat(refused(() -> service.create(A, ADMIN, new CreateFranchiseCommand(List.of(withChoice("FOOD", 3, null, null)), null, "f@x.co", "F",
                "9000000005"))).getMessage()).as("nothing applies and none given").contains("fee");
        // a fee given in the request always wins
        assertThat(service.create(A, ADMIN, new CreateFranchiseCommand(List.of(withChoice(RIDE, 3, "99", null)), null, "g@x.co", "G", "9000000006"))
                .application(RIDE).orElseThrow().fee()).isEqualByComparingTo("99.00");
    }

    // ---- atomicity and refusals ----

    @Test
    void invalidLinesCreateNothingNotTheFranchiseNotTheOwnerLoginNotAPlan() {
        List<PlanLine> broken = List.of(new PlanLine(CommissionParty.PLATFORM, 1000), new PlanLine(CommissionParty.OWNER, 8000));

        FranchiseException error = refused(() -> open(A, withChoice(MATRI, 5, "1000", new PackageChoice(null, broken, null, null))));

        assertThat(error.kind()).isEqualTo(Kind.INVALID);
        assertThat(count("select count(*) from franchise")).isZero();
        assertThat(count("select count(*) from commission_plan")).isZero();
        assertThat(uam.loginsCreated.get()).as("no owner login was made for a request that cannot succeed").isZero();
    }

    @Test
    void aFailureWhileCreatingThePlansRollsTheWholeFranchiseBackWithItsLinks() {
        ReferralPlanUseCase failing = mock(ReferralPlanUseCase.class);
        when(failing.create(any(), any(), any())).thenThrow(new IllegalStateException("database gone"));
        FranchiseService broken = new FranchiseService(franchiseStore, uam, new FranchiseSettings("RBM", 5, "FRANCHISE_OWNER", "FRANCHISE_AGENT", "INR"),
                db.transaction(), new NoMail(), new io.micrometer.core.instrument.simple.SimpleMeterRegistry(), applier(failing));
        String gold = namedCommission(A, "Gold", MATRI, lines(1500, 1000));
        PackageTemplate matri = makeTemplate(A, "Starter", MATRI, null, gold, null);

        assertThatThrownBy(() -> broken.create(A, ADMIN, new CreateFranchiseCommand(List.of(withChoice(MATRI, 5, "1000",
                new PackageChoice(matri.id(), lines(1500, 1000), ReferralRate.percentage(100), null))), null, "o@x.co", "Owner", "9000000001")))
                .isInstanceOf(IllegalStateException.class);

        assertThat(count("select count(*) from franchise")).as("the franchise is rolled back with its own plan and its links").isZero();
        assertThat(count("select count(*) from commission_plan where scope_level = 'FRANCHISE'")).isZero();
        assertThat(count("select count(*) from franchise_plan_link")).isZero();
        assertThat(count("select count(*) from franchise_application")).isZero();
    }

    @Test
    void ownCommissionNeedsTheCommissionPrivilegeOwnReferralTheReferralPrivilegeAndLinkingNeither() {
        String gold = namedCommission(A, "Gold", MATRI, lines(1500, 1000));
        String referral = namedReferral(A, "Referral", MATRI, ReferralRate.percentage(100));
        PackageTemplate matri = makeTemplate(A, "Starter", MATRI, null, gold, referral);
        uam.privileges.clear();

        assertThat(open(A, withChoice(MATRI, null, "1", from(matri))).code()).as("linking to named plans needs no privilege").isEqualTo("RBM-00001");
        FranchiseException noCommission = refused(() -> service.create(A, ADMIN, new CreateFranchiseCommand(List.of(withChoice(MATRI, 5, "1",
                new PackageChoice(null, lines(1500, 1000), null, null))), null, "second@x.co", "Second", "9000000002")));
        assertThat(noCommission.kind()).isEqualTo(Kind.FORBIDDEN);
        assertThat(noCommission.getMessage()).contains("COMMISSION_PLAN_CREATE");
        uam.privileges.add(ADMIN + ":COMMISSION_PLAN_CREATE");
        FranchiseException noReferral = refused(() -> service.create(A, ADMIN, new CreateFranchiseCommand(List.of(withChoice(MATRI, 5, "1",
                new PackageChoice(null, lines(1500, 1000), ReferralRate.percentage(100), null))), null, "third@x.co", "Third", "9000000003")));
        assertThat(noReferral.getMessage()).contains("REFERRAL_PLAN_CREATE");
        assertThat(service.create(A, ADMIN, new CreateFranchiseCommand(List.of(withChoice(MATRI, 5, "1",
                new PackageChoice(null, lines(1500, 1000), null, null))), null, "fourth@x.co", "Fourth", "9000000004")).code()).isEqualTo("RBM-00002");
    }

    @Test
    void aTemplateThatIsOffOrForAnotherApplicationIsRefused() {
        PackageTemplate matri = makeTemplate(A, "Matrimony starter", MATRI, null, null, null);
        PackageTemplate stillOn = makeTemplate(A, "Matrimony on", MATRI, null, null, null);
        templates.update(A, ADMIN, matri.id(), template("Matrimony starter", MATRI, null, null, null, false, matri.version()));

        assertThat(refused(() -> open(A, withChoice(MATRI, null, "1", from(matri)))).getMessage()).contains("switched off");
        assertThat(refused(() -> open(A, withChoice(RIDE, null, "1", from(stillOn)))).getMessage()).contains("is for MATRIMONY");
        assertThat(open(A, withChoice(MATRI, null, "1", from(stillOn))).application(MATRI).orElseThrow().agentLimit()).isEqualTo(20);
        assertThat(count("select count(*) from franchise")).isEqualTo(1);
    }

    // ---- attaching never subscribes or grants: the organization must already be subscribed ----

    @Test
    void takingAnApplicationNeverSubscribesOrGrantsAnythingAndAnUnsubscribedOrganizationGets409() {
        uam.everyoneSubscribed = false;
        uam.organizationNames.put(A, "Acme Matrimonials");
        uam.applicationInfo.put(MATRI, new com.railcab.franchise.domain.UamAccess.ApplicationInfo(MATRI, "Matrimony", null, null));

        FranchiseException error = refused(() -> open(A, withChoice(MATRI, 5, "1000", null)));

        assertThat(error.kind()).isEqualTo(Kind.CONFLICT);
        assertThat(error.getMessage()).isEqualTo("Subscribe Acme Matrimonials to Matrimony first in Access management > Organizations");
        assertThat(count("select count(*) from franchise")).isZero();
        assertThat(uam.loginsCreated.get()).as("no owner login for a refused request").isZero();
        assertThat(uam.subscriptions).isEmpty();

        uam.subscriptions.add(A + ":" + MATRI);
        FranchiseView franchise = open(A, withChoice(MATRI, 1, "1000", null));
        assertThat(uam.subscriptions).containsExactly(A + ":" + MATRI);
        assertThat(uam.usersById.get(franchise.ownerUserId()).roles()).as("the fixed owner role is still given").containsExactly("FRANCHISE_OWNER_MATRIMONY");

        FranchiseException addApplication = refused(() -> service.addApplication(A, ADMIN, franchise.unitId(), withChoice(RIDE, 5, "1", null)));
        assertThat(addApplication.kind()).isEqualTo(Kind.CONFLICT);
        assertThat(addApplication.getMessage()).isEqualTo("Subscribe Acme Matrimonials to RIDE first in Access management > Organizations");
        uam.subscriptions.clear();
        FranchiseException addAgent = refused(() -> service.addAgent(A, franchise.ownerUserId(), franchise.unitId(),
                new AddAgentCommand(MATRI, "Asha", "asha@x.co", null)));
        assertThat(addAgent.kind()).isEqualTo(Kind.CONFLICT);
        assertThat(uam.createdLogins).containsExactly("owner@x.co");
        assertThat(count("select count(*) from franchise_member where member_type = 'AGENT'")).as("no place was reserved").isZero();
    }
}
