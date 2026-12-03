package com.railcab.franchise.domain.setup;

import java.util.List;

/**
 * What an organization still has to set up before it can sell, for its operating model. It only reports: nothing is created
 * or copied (the values belong in the commission plans, package templates and franchise plans the organization makes itself).
 *
 * @param operatingModel           the model in force today: DIRECT, FRANCHISE or HYBRID
 * @param franchisesUsed           true when the model uses franchises (FRANCHISE or HYBRID), so package templates and franchise plans count
 * @param placesLoaded             whether the shared list of places has any active place (franchise plans and coverage need them)
 * @param applications             one row per application the organization is subscribed to, in code order
 * @param applicationsWithoutPlace franchise applications that cover no place, so no sale is ever routed to them (capped list)
 * @param citiesWithoutPlace       operating cities (Rider_ConfigService) not linked to a usable place; listed only when franchises are
 *                                 used, since sales there are then matched from the pickup point alone
 */
public record SetupChecklist(String operatingModel, boolean franchisesUsed, boolean placesLoaded, List<ApplicationSetup> applications,
                             List<PlacelessApplication> applicationsWithoutPlace, List<CityWithoutPlace> citiesWithoutPlace) {

    public SetupChecklist {
        applications = List.copyOf(applications);
        applicationsWithoutPlace = applicationsWithoutPlace == null ? List.of() : List.copyOf(applicationsWithoutPlace);
        citiesWithoutPlace = citiesWithoutPlace == null ? List.of() : List.copyOf(citiesWithoutPlace);
    }

    /** A checklist without the place checks. */
    public SetupChecklist(String operatingModel, boolean franchisesUsed, boolean placesLoaded, List<ApplicationSetup> applications) {
        this(operatingModel, franchisesUsed, placesLoaded, applications, List.of(), List.of());
    }

    /**
     * One application's set-up.
     *
     * @param applicationCode the application (the vertical of its money rules)
     * @param commissionPlan  a commission plan for the application, or a platform-wide one, is in force today
     * @param packageTemplate an active package template exists; null when the model uses no franchises
     * @param franchisePlan   a franchise plan exists for any place; null when the model uses no franchises
     */
    public record ApplicationSetup(String applicationCode, boolean commissionPlan, Boolean packageTemplate, Boolean franchisePlan) {

        /** True when nothing is missing for this application. */
        public boolean complete() {
            return commissionPlan && !Boolean.FALSE.equals(packageTemplate) && !Boolean.FALSE.equals(franchisePlan);
        }
    }

    /**
     * An application of an open (not closed) franchise with no place.
     *
     * @param locationBased true when the application is sold by place, so the franchise gets no sale until a place is set
     */
    public record PlacelessApplication(String franchiseId, String franchiseCode, String franchiseStatus, String applicationCode,
                                       boolean locationBased) {
    }

    /**
     * An operating city whose place link is missing or points at a place that is unknown or switched off.
     *
     * @param locationId the stored link, null when the city has none
     */
    public record CityWithoutPlace(String cityCode, String cityName, String locationId) {
    }

    /** True when the organization has at least one application and nothing is missing. */
    public boolean complete() {
        return !applications.isEmpty() && (!franchisesUsed || placesLoaded) && applications.stream().allMatch(ApplicationSetup::complete)
                && applicationsWithoutPlace.stream().noneMatch(PlacelessApplication::locationBased)
                && (!franchisesUsed || citiesWithoutPlace.isEmpty());
    }
}
