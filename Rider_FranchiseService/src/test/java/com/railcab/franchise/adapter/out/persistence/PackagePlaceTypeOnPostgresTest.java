package com.railcab.franchise.adapter.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import java.math.BigDecimal;
import java.time.LocalDate;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.railcab.franchise.application.CommissionPlanUseCase;
import com.railcab.franchise.application.FeeScheduleService;
import com.railcab.franchise.application.FeeScheduleUseCase;
import com.railcab.franchise.application.FranchisePackageApplier;
import com.railcab.franchise.application.NamedPlanService;
import com.railcab.franchise.application.PackageTemplateService;
import com.railcab.franchise.application.PackageTemplateUseCase;
import com.railcab.franchise.application.ReferralPlanUseCase;
import com.railcab.franchise.application.RuleResolver;
import com.railcab.franchise.domain.FranchiseException;
import com.railcab.franchise.domain.FranchiseException.Kind;
import com.railcab.franchise.domain.FranchiseModels.ApplicationTerms;
import com.railcab.franchise.domain.FranchiseModels.PackageChoice;
import com.railcab.franchise.domain.FranchiseSettings;
import com.railcab.franchise.domain.fee.FeeTermsDraft;
import com.railcab.franchise.domain.fee.FeeValueType;
import com.railcab.franchise.domain.fee.GstTreatment;
import com.railcab.franchise.domain.location.Location;
import com.railcab.franchise.domain.location.LocationType;
import com.railcab.franchise.domain.named.NamedPlanCodes;
import com.railcab.franchise.domain.named.NamedPlanKind;
import com.railcab.franchise.domain.packages.PackageTemplate;
import com.railcab.franchise.domain.rule.RuleScope;
import com.railcab.franchise.support.PostgresTestDatabase;
import com.railcab.franchise.support.TestSettings;

/**
 * A package for one type of place, on a real PostgreSQL: the type is saved and read back, and a franchise opened from the package takes
 * its agent places and fee from the franchise plan ("Fees by place type") that applies to its place, unless the request or the package's
 * named fee plan says otherwise. A place of another type, or no place, is refused; an organization never sees another's plans.
 */
class PackagePlaceTypeOnPostgresTest extends LocationTestSupport {
    private static final String APP = "MATRIMONY";
    private static final LocalDate TODAY = LocalDate.parse("2026-10-31");

    private PackageTemplateService templates;
    private FranchisePackageApplier applier;
    private FeeScheduleService fees;
    private NamedPlanService namedPlans;
    private Location krishna;
    private Location nuzvid;
    private Location vizag;

    @BeforeEach
    void packages() {
        var clock = PostgresTestDatabase.CLOCK;
        var settings = new FranchiseSettings("RBM", 5, "FRANCHISE_OWNER", "FRANCHISE_AGENT", "INR");
        var franchiseStore = new JdbcFranchiseStore(db.jdbc(), clock);
        var feeStore = new JdbcFeeScheduleStore(db.jdbc(), db.transaction(), clock);
        var commissionStore = new JdbcCommissionPlanStore(db.jdbc(), db.transaction(), clock);
        var referralStore = new JdbcReferralPlanStore(db.jdbc(), db.transaction(), clock);
        var linkStore = new JdbcPlanLinkStore(db.jdbc(), clock);
        var templateStore = new JdbcPackageTemplateStore(db.jdbc(), clock);
        var resolver = new RuleResolver(feeStore, commissionStore, referralStore, new JdbcPayoutRuleStore(db.jdbc(), db.transaction(), clock), linkStore);
        namedPlans = new NamedPlanService(new JdbcNamedPlanStore(db.jdbc(), clock), uam, audit);
        fees = new FeeScheduleService(feeStore, franchiseStore, TestSettings.core(), settings, audit, clock);
        templates = new PackageTemplateService(templateStore, uam, namedPlans, audit);
        applier = new FranchisePackageApplier(templateStore, mock(CommissionPlanUseCase.class), mock(ReferralPlanUseCase.class), uam,
                TestSettings.core(), clock, feeStore, resolver, linkStore, planService, locationStore);

        Location ap = place("STATE", "AP", "Andhra Pradesh", null);
        krishna = place("DISTRICT", "AP-KR", "Krishna", ap);
        nuzvid = place("TOWN", "NUZVID", "Nuzvid", krishna);
        vizag = place("CITY", "VZG", "Vizag", krishna);
    }

    private PackageTemplate townPackage(String tenant, String name, String feePlan) {
        return templates.create(tenant, ADMIN, new PackageTemplateUseCase.Command(name, APP, "d", "TOWN", feePlan, null, null, null, null));
    }

    private static ApplicationTerms terms(PackageTemplate template, Integer limit, String fee, Location place) {
        return new ApplicationTerms(APP, limit, fee == null ? null : new BigDecimal(fee), null, new PackageChoice(template.id(), null, null, null),
                place == null ? null : place.id());
    }

    private static FranchiseException refused(Runnable action) {
        return (FranchiseException) org.junit.jupiter.api.Assertions.assertThrows(FranchiseException.class, action::run);
    }

    @Test
    void thePlaceTypeIsSavedReadBackChangedAndClearedAndAnUnknownTypeIsRefused() {
        PackageTemplate saved = templates.create(A, ADMIN, new PackageTemplateUseCase.Command("Town", APP, "d", " town ", null, null, null, null, null));
        assertThat(saved.placeType()).isEqualTo(LocationType.TOWN);
        assertThat(templates.get(A, saved.id()).placeType()).isEqualTo(LocationType.TOWN);

        PackageTemplate cleared = templates.update(A, ADMIN, saved.id(),
                new PackageTemplateUseCase.Command("Town", APP, "d", " ", null, null, null, null, saved.version()));
        assertThat(cleared.placeType()).as("blank means any place").isNull();
        assertThat(templates.get(A, saved.id()).placeType()).isNull();

        FranchiseException unknown = refused(() -> templates.create(A, ADMIN,
                new PackageTemplateUseCase.Command("Hamlet", APP, "d", "HAMLET", null, null, null, null, null)));
        assertThat(unknown.kind()).isEqualTo(Kind.INVALID);
        assertThat(unknown.getMessage()).contains("Unknown place type: HAMLET");
    }

    @Test
    void aFranchiseTakesItsAgentPlacesAndFeeFromTheTypeDefaultOfItsPlace() {
        typeDefault(A, APP, "TOWN", krishna, 20, "20000");
        typeDefault(A, APP, "CITY", krishna, 50, "50000");
        PackageTemplate pkg = townPackage(A, "Town package", null);

        ApplicationTerms filled = applier.fillFromTemplate(A, terms(pkg, null, null, nuzvid));

        assertThat(filled.agentLimit()).as("the place plan's agents").isEqualTo(20);
        assertThat(filled.fee()).isEqualByComparingTo("20000");
        assertThat(filled.currency()).isEqualTo("INR");
        assertThat(filled.locationId()).isEqualTo(nuzvid.id());
    }

    @Test
    void anOwnPlanOfThePlaceComesBeforeTheTypeDefault() {
        typeDefault(A, APP, "TOWN", krishna, 20, "20000");
        planAt(A, APP, nuzvid, 99);
        PackageTemplate pkg = townPackage(A, "Town package", null);

        ApplicationTerms filled = applier.fillFromTemplate(A, terms(pkg, null, null, nuzvid));

        assertThat(filled.agentLimit()).isEqualTo(99);
        assertThat(filled.fee()).isEqualByComparingTo("1000");
    }

    @Test
    void valuesInTheRequestComeBeforeThePlaceTypePlan() {
        typeDefault(A, APP, "TOWN", krishna, 20, "20000");
        PackageTemplate pkg = townPackage(A, "Town package", null);

        ApplicationTerms filled = applier.fillFromTemplate(A, terms(pkg, 7, "1.50", nuzvid));

        assertThat(filled.agentLimit()).isEqualTo(7);
        assertThat(filled.fee()).isEqualByComparingTo("1.50");
    }

    @Test
    void aNamedFeePlanComesBeforeThePlaceTypePlanForBothTheFeeAndTheAgentPlaces() {
        typeDefault(A, APP, "TOWN", krishna, 20, "20000");
        RuleScope scope = namedPlans.register(A, ADMIN, NamedPlanKind.FEE_SCHEDULE, RuleScope.ofPlan(NamedPlanCodes.codeOf(null, "Starter fee"), APP),
                "Starter fee");
        fees.create(A, ADMIN, new FeeScheduleUseCase.Command(scope,
                new FeeTermsDraft(FeeValueType.FIXED, new BigDecimal("100000"), null, null, null, null, GstTreatment.INCLUSIVE, null),
                null, 30, null, TODAY, null, null));
        PackageTemplate pkg = townPackage(A, "Town package", scope.planCode());

        ApplicationTerms filled = applier.fillFromTemplate(A, terms(pkg, null, null, nuzvid));

        assertThat(filled.fee()).isEqualByComparingTo("100000");
        assertThat(filled.agentLimit()).as("the fee plan's most agents, not the place type's 20").isEqualTo(30);
    }

    @Test
    void withNoPlaceTheFranchiseIsAskedToChooseOne() {
        PackageTemplate pkg = townPackage(A, "Town package", null);

        FranchiseException error = refused(() -> applier.fillFromTemplate(A, terms(pkg, null, null, null)));

        assertThat(error.kind()).isEqualTo(Kind.INVALID);
        assertThat(error.getMessage()).contains("is for a town").contains("choose the place");
    }

    @Test
    void aPlaceOfAnotherTypeOrAnUnknownPlaceIsRefused() {
        PackageTemplate pkg = townPackage(A, "Town package", null);

        FranchiseException wrongType = refused(() -> applier.fillFromTemplate(A, terms(pkg, null, null, vizag)));
        assertThat(wrongType.kind()).isEqualTo(Kind.INVALID);
        assertThat(wrongType.getMessage()).contains("is for a town").contains("Vizag is a city");

        ApplicationTerms missing = new ApplicationTerms(APP, null, null, null, new PackageChoice(pkg.id(), null, null, null), "no-such-place");
        assertThat(refused(() -> applier.fillFromTemplate(A, missing)).getMessage()).contains("Unknown place: no-such-place");
    }

    @Test
    void whenNoFranchisePlanCoversThePlaceTheAgentPlacesAreThePlatformDefaultAndTheFeeIsLeftToTheSchedule() {
        PackageTemplate pkg = townPackage(A, "Town package", null);

        ApplicationTerms filled = applier.fillFromTemplate(A, terms(pkg, null, null, nuzvid));

        assertThat(filled.agentLimit()).as("the platform agent cap default").isEqualTo(TestSettings.core().agentCapDefault());
        assertThat(filled.fee()).as("no fee schedule applies either").isNull();
    }

    @Test
    void anotherOrganizationsPlansAreNeverUsed() {
        typeDefault(B, APP, "TOWN", krishna, 20, "20000");
        PackageTemplate pkg = townPackage(A, "Town package", null);

        ApplicationTerms filled = applier.fillFromTemplate(A, terms(pkg, null, null, nuzvid));

        assertThat(filled.agentLimit()).isEqualTo(TestSettings.core().agentCapDefault());
        assertThat(filled.fee()).isNull();
    }

    @Test
    void aPackageForAnyPlaceIgnoresThePlaceTypePlans() {
        typeDefault(A, APP, "TOWN", krishna, 20, "20000");
        PackageTemplate any = templates.create(A, ADMIN, new PackageTemplateUseCase.Command("Any", APP, "d", null, null, null, null, null, null));

        ApplicationTerms filled = applier.fillFromTemplate(A, terms(any, null, null, nuzvid));

        assertThat(filled.agentLimit()).isEqualTo(TestSettings.core().agentCapDefault());
        assertThat(filled.fee()).isNull();
        assertThat(any.placeType()).isNull();
    }
}
