package com.railcab.franchise.adapter.in.web;

import java.util.List;

import com.railcab.franchise.domain.setup.SetupChecklist;

/** The set-up checklist as the API answers it, with the "complete" flags worked out. */
record SetupChecklistResponse(String operatingModel, boolean franchisesUsed, boolean placesLoaded, boolean complete,
                              List<Application> applications, List<PlacelessApplication> applicationsWithoutPlace,
                              List<CityWithoutPlace> citiesWithoutPlace) {

    /** One application's set-up; null for an item the organization's model does not need. */
    record Application(String applicationCode, boolean commissionPlan, Boolean packageTemplate, Boolean franchisePlan, boolean complete) {
    }

    /** A franchise application with no place; {@code locationBased} true means it gets no sale until one is set. */
    record PlacelessApplication(String franchiseId, String franchiseCode, String franchiseStatus, String applicationCode,
                                boolean locationBased) {
    }

    /** An operating city not linked to a usable place. */
    record CityWithoutPlace(String cityCode, String cityName, String locationId) {
    }

    static SetupChecklistResponse from(SetupChecklist checklist) {
        return new SetupChecklistResponse(checklist.operatingModel(), checklist.franchisesUsed(), checklist.placesLoaded(),
                checklist.complete(), checklist.applications().stream().map(app -> new Application(app.applicationCode(),
                        app.commissionPlan(), app.packageTemplate(), app.franchisePlan(), app.complete())).toList(),
                checklist.applicationsWithoutPlace().stream().map(a -> new PlacelessApplication(a.franchiseId(), a.franchiseCode(),
                        a.franchiseStatus(), a.applicationCode(), a.locationBased())).toList(),
                checklist.citiesWithoutPlace().stream().map(c -> new CityWithoutPlace(c.cityCode(), c.cityName(), c.locationId())).toList());
    }
}
