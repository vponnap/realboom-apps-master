package com.railcab.franchise.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.railcab.franchise.adapter.out.catalog.ConstantApplicationPlaceRule;
import com.railcab.franchise.domain.FranchiseConstants;
import com.railcab.franchise.domain.FranchiseException;
import com.railcab.franchise.domain.FranchisePlanStore;
import com.railcab.franchise.domain.FranchiseStore;
import com.railcab.franchise.domain.FranchiseStore.ApplicationWithoutPlace;
import com.railcab.franchise.domain.setup.OperatingCities;
import com.railcab.franchise.domain.setup.OperatingCities.CityLink;
import com.railcab.franchise.domain.setup.SetupChecklist.CityWithoutPlace;
import com.railcab.franchise.domain.setup.SetupChecklist.PlacelessApplication;
import com.railcab.franchise.domain.Paging;
import com.railcab.franchise.domain.commission.CommissionPlan;
import com.railcab.franchise.domain.commission.CommissionPlanStore;
import com.railcab.franchise.domain.location.LocationStore;
import com.railcab.franchise.domain.packages.PackageTemplateStore;
import com.railcab.franchise.domain.rule.RuleScope;
import com.railcab.franchise.domain.setup.SetupChecklist;
import com.railcab.franchise.domain.setup.SetupChecklist.ApplicationSetup;
import com.railcab.franchise.support.FakeUamAccess;

/**
 * The set-up checklist: the model from UAM, one row per subscribed application, package templates and franchise plans only for
 * models that use franchises, a platform-wide commission plan counting for every application, and only the caller's organization.
 */
class SetupChecklistServiceTest {
    private static final LocalDate TODAY = LocalDate.of(2026, 11, 8);

    private final FakeUamAccess uam = new FakeUamAccess();
    private final CommissionPlanStore commissionPlans = mock(CommissionPlanStore.class);
    private final PackageTemplateStore packageTemplates = mock(PackageTemplateStore.class);
    private final FranchisePlanStore franchisePlans = mock(FranchisePlanStore.class);
    private final LocationStore locations = mock(LocationStore.class);
    private final SetupChecklistService service = new SetupChecklistService(uam, commissionPlans, packageTemplates, franchisePlans,
            locations, Clock.fixed(Instant.parse("2026-11-08T10:00:00Z"), ZoneOffset.UTC));

    private static <T> Paging.Result<T> total(long count) {
        return new Paging.Result<>(List.of(), 0, 1, count);
    }

    @BeforeEach
    void setUp() {
        uam.subscriptions.add("org-a:MATRI_APP");
        uam.subscriptions.add("org-a:RIDE");
        uam.subscriptions.add("org-b:FOOD");
        when(commissionPlans.findEffective(any(), any(RuleScope.class), any())).thenReturn(Optional.empty());
        when(commissionPlans.findEffective(eq("org-a"), eq(RuleScope.ofVertical("RIDE")), eq(TODAY))).thenReturn(Optional.of(mock(CommissionPlan.class)));
        when(packageTemplates.list(any(), any(), any())).thenReturn(total(0));
        when(packageTemplates.list(eq("org-a"), argThat(f -> "RIDE".equals(f.applicationCode()) && Boolean.TRUE.equals(f.active())), any()))
                .thenReturn(total(1));
        when(franchisePlans.search(any(), any(), any())).thenReturn(total(0));
        when(locations.search(any(), any())).thenReturn(total(4));
    }

    @Test
    void aCompanyRunOrganizationNeedsOnlyCommissionPlans() {
        SetupChecklist list = service.checklist("org-a");

        assertThat(list.operatingModel()).isEqualTo("DIRECT");
        assertThat(list.franchisesUsed()).isFalse();
        assertThat(list.placesLoaded()).isTrue();
        assertThat(list.applications()).containsExactly(new ApplicationSetup("MATRI_APP", false, null, null),
                new ApplicationSetup("RIDE", true, null, null));
        assertThat(list.complete()).isFalse();
        verify(packageTemplates, never()).list(any(), any(), any());
        verify(franchisePlans, never()).search(any(), any(), any());
    }

    @Test
    void aFranchiseOrHybridOrganizationAlsoNeedsPackageTemplatesAndFranchisePlans() {
        uam.operatingModels.put("org-a", "hybrid");

        SetupChecklist list = service.checklist(" org-a ");

        assertThat(list.operatingModel()).isEqualTo("HYBRID");
        assertThat(list.franchisesUsed()).isTrue();
        assertThat(list.applications()).containsExactly(new ApplicationSetup("MATRI_APP", false, false, false),
                new ApplicationSetup("RIDE", true, true, false));
        assertThat(list.applications().get(1).complete()).isFalse();
    }

    @Test
    void aPlatformWidePlanCountsForEveryApplicationAndAFullSetupIsComplete() {
        when(commissionPlans.findEffective("org-a", RuleScope.platform(), TODAY)).thenReturn(Optional.of(mock(CommissionPlan.class)));

        SetupChecklist list = service.checklist("org-a");

        assertThat(list.applications()).extracting(ApplicationSetup::commissionPlan).containsOnly(true);
        assertThat(list.complete()).isTrue();
    }

    @Test
    void anUnknownModelIsCompanyRunAndAnotherOrganizationSeesOnlyItsOwn() {
        uam.operatingModels.put("org-b", "SOMETHING_NEW");

        SetupChecklist list = service.checklist("org-b");

        assertThat(list.operatingModel()).isEqualTo("DIRECT");
        assertThat(list.applications()).containsExactly(new ApplicationSetup("FOOD", false, null, null));
        verify(commissionPlans, never()).findEffective(eq("org-a"), any(RuleScope.class), any());
    }

    @Test
    void noPlacesNoApplicationsAndNoOrganization() {
        uam.operatingModels.put("org-c", "FRANCHISE");
        when(locations.search(any(), any())).thenReturn(total(0));

        SetupChecklist list = service.checklist("org-c");

        assertThat(list.placesLoaded()).isFalse();
        assertThat(list.applications()).isEmpty();
        assertThat(list.complete()).isFalse();
        assertThatThrownBy(() -> service.checklist(" ")).isInstanceOf(FranchiseException.class);
    }

    @Test
    void franchiseApplicationsWithoutAPlaceAndCitiesWithoutAPlaceAreListedForTheCallersOrganization() {
        FranchiseStore franchises = mock(FranchiseStore.class);
        OperatingCities cities = mock(OperatingCities.class);
        SetupChecklistService withPlaces = new SetupChecklistService(uam, commissionPlans, packageTemplates, franchisePlans, locations,
                Clock.fixed(Instant.parse("2026-11-08T10:00:00Z"), ZoneOffset.UTC), franchises, new ConstantApplicationPlaceRule(), cities);
        uam.operatingModels.put("org-a", "FRANCHISE");
        when(franchisePlans.search(any(), any(), any())).thenReturn(total(1));
        when(packageTemplates.list(any(), any(), any())).thenReturn(total(1));
        when(commissionPlans.findEffective(any(), any(RuleScope.class), any())).thenReturn(Optional.of(mock(CommissionPlan.class)));
        when(franchises.applicationsWithoutPlace("org-a", FranchiseConstants.MAX_PLACELESS_LISTED)).thenReturn(List.of(
                new ApplicationWithoutPlace("f-1", "RBM-00001", "ACTIVE", "BESTRIDE_RIDER_APP"),
                new ApplicationWithoutPlace("f-2", "RBM-00002", "SUSPENDED", "MATRI_APP")));
        when(cities.cities("org-a")).thenReturn(List.of(new CityLink("VJW", "Vijayawada", "loc-vjw"),
                new CityLink("GNT", "Guntur", null), new CityLink("TNL", "Tenali", "loc-gone")));
        when(locations.usable("loc-vjw")).thenReturn(true);
        when(locations.usable("loc-gone")).thenReturn(false);

        SetupChecklist list = withPlaces.checklist("org-a");

        assertThat(list.applicationsWithoutPlace()).containsExactly(
                new PlacelessApplication("f-1", "RBM-00001", "ACTIVE", "BESTRIDE_RIDER_APP", true),
                new PlacelessApplication("f-2", "RBM-00002", "SUSPENDED", "MATRI_APP", false));
        assertThat(list.citiesWithoutPlace()).containsExactly(new CityWithoutPlace("GNT", "Guntur", null),
                new CityWithoutPlace("TNL", "Tenali", "loc-gone"));
        // Every plan is there, but a ride franchise that can never receive a sale keeps the checklist open.
        assertThat(list.applications()).allMatch(ApplicationSetup::complete);
        assertThat(list.complete()).isFalse();
        verify(franchises, never()).applicationsWithoutPlace(eq("org-b"), org.mockito.ArgumentMatchers.anyInt());
    }

    @Test
    void aCompanyRunOrganizationIsNotAskedAboutCityPlaces() {
        FranchiseStore franchises = mock(FranchiseStore.class);
        OperatingCities cities = mock(OperatingCities.class);
        SetupChecklistService withPlaces = new SetupChecklistService(uam, commissionPlans, packageTemplates, franchisePlans, locations,
                Clock.fixed(Instant.parse("2026-11-08T10:00:00Z"), ZoneOffset.UTC), franchises, new ConstantApplicationPlaceRule(), cities);

        SetupChecklist list = withPlaces.checklist("org-a");

        assertThat(list.citiesWithoutPlace()).isEmpty();
        assertThat(list.applicationsWithoutPlace()).isEmpty();
        verify(cities, never()).cities(any());
    }
}
