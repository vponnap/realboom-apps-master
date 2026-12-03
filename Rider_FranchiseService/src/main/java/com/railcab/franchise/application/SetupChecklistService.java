package com.railcab.franchise.application;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;

import org.springframework.stereotype.Service;

import com.railcab.franchise.domain.ApplicationPlaceRule;
import com.railcab.franchise.domain.FranchiseConstants;
import com.railcab.franchise.domain.FranchiseException;
import com.railcab.franchise.domain.FranchisePlanStore;
import com.railcab.franchise.domain.FranchiseStore;
import com.railcab.franchise.domain.Paging;
import com.railcab.franchise.domain.UamAccess;
import com.railcab.franchise.domain.commission.CommissionPlanStore;
import com.railcab.franchise.domain.location.LocationFilter;
import com.railcab.franchise.domain.location.LocationStore;
import com.railcab.franchise.domain.packages.PackageTemplateStore;
import com.railcab.franchise.domain.plan.PlanFilter;
import com.railcab.franchise.domain.rule.RuleScope;
import com.railcab.franchise.domain.setup.OperatingCities;
import com.railcab.franchise.domain.setup.OperatingModels;
import com.railcab.franchise.domain.setup.SetupChecklist;
import com.railcab.franchise.domain.setup.SetupChecklist.ApplicationSetup;
import com.railcab.franchise.domain.setup.SetupChecklist.CityWithoutPlace;
import com.railcab.franchise.domain.setup.SetupChecklist.PlacelessApplication;

/**
 * Builds the set-up checklist from what already exists: the operating model and subscriptions from UAM (two calls, whatever
 * the number of applications), then per application this organization's own commission plans, package templates and franchise
 * plans, the organization's franchise applications that cover no place, and (when franchises are used) the operating cities not
 * linked to a usable place. Every read is for the caller's organization only. A UAM outage is an error (503), never an empty
 * checklist; a Config outage only leaves the city list empty.
 */
@Service
public class SetupChecklistService implements SetupChecklistUseCase {

    private static final Paging.Query ANY = new Paging.Query(0, 1);

    private final UamAccess uam;
    private final CommissionPlanStore commissionPlans;
    private final PackageTemplateStore packageTemplates;
    private final FranchisePlanStore franchisePlans;
    private final LocationStore locations;
    private final Clock clock;
    /** The place checks; null (tests of the plan checks only) leaves both lists empty. */
    private final FranchiseStore franchises;
    private final ApplicationPlaceRule placeRule;
    private final OperatingCities cities;

    public SetupChecklistService(UamAccess uam, CommissionPlanStore commissionPlans, PackageTemplateStore packageTemplates,
                                 FranchisePlanStore franchisePlans, LocationStore locations, Clock clock) {
        this(uam, commissionPlans, packageTemplates, franchisePlans, locations, clock, null, null, null);
    }

    @org.springframework.beans.factory.annotation.Autowired
    public SetupChecklistService(UamAccess uam, CommissionPlanStore commissionPlans, PackageTemplateStore packageTemplates,
                                 FranchisePlanStore franchisePlans, LocationStore locations, Clock clock, FranchiseStore franchises,
                                 ApplicationPlaceRule placeRule, OperatingCities cities) {
        this.uam = uam;
        this.commissionPlans = commissionPlans;
        this.packageTemplates = packageTemplates;
        this.franchisePlans = franchisePlans;
        this.locations = locations;
        this.clock = clock;
        this.franchises = franchises;
        this.placeRule = placeRule;
        this.cities = cities;
    }

    @Override
    public SetupChecklist checklist(String tenantId) {
        if (tenantId == null || tenantId.isBlank()) {
            throw FranchiseException.invalid("Organization is required");
        }
        String tenant = tenantId.trim();
        String model = OperatingModels.normalize(uam.operatingModel(tenant));
        boolean franchisesUsed = OperatingModels.usesFranchises(model);
        LocalDate today = LocalDate.now(clock);
        boolean platformPlan = commissionPlans.findEffective(tenant, RuleScope.platform(), today).isPresent();
        List<ApplicationSetup> applications = uam.subscribedApplications(tenant).stream().map(code -> new ApplicationSetup(code,
                platformPlan || commissionPlans.findEffective(tenant, RuleScope.ofVertical(code), today).isPresent(),
                franchisesUsed ? packageTemplates.list(tenant, new PackageTemplateStore.Filter(code, true, null), ANY).totalElements() > 0 : null,
                franchisesUsed ? franchisePlans.search(tenant, new PlanFilter(code, null, null, null, null, null, null), ANY).totalElements() > 0 : null))
                .toList();
        boolean places = locations.search(new LocationFilter(null, null, null, null, true, false, null), ANY).totalElements() > 0;
        return new SetupChecklist(model, franchisesUsed, places, applications, placeless(tenant),
                franchisesUsed ? citiesWithoutPlace(tenant) : List.of());
    }

    private List<PlacelessApplication> placeless(String tenant) {
        if (franchises == null) {
            return List.of();
        }
        return franchises.applicationsWithoutPlace(tenant, FranchiseConstants.MAX_PLACELESS_LISTED).stream()
                .map(a -> new PlacelessApplication(a.franchiseId(), a.franchiseCode(), a.franchiseStatus(), a.applicationCode(),
                        placeRule != null && placeRule.isLocationBased(a.applicationCode())))
                .toList();
    }

    private List<CityWithoutPlace> citiesWithoutPlace(String tenant) {
        if (cities == null) {
            return List.of();
        }
        return cities.cities(tenant).stream()
                .filter(city -> city.locationId() == null || !locations.usable(city.locationId()))
                .map(city -> new CityWithoutPlace(city.code(), city.name(), city.locationId()))
                .toList();
    }
}
