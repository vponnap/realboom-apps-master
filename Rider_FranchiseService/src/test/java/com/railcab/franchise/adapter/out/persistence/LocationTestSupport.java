package com.railcab.franchise.adapter.out.persistence;

import java.math.BigDecimal;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;

import com.railcab.franchise.application.FranchisePlanService;
import com.railcab.franchise.application.LocationImportService;
import com.railcab.franchise.application.LocationService;
import com.railcab.franchise.application.LocationUseCase;
import com.railcab.franchise.domain.FranchiseModels.FranchisePlan;
import com.railcab.franchise.domain.FranchiseModels.PlanCommand;
import com.railcab.franchise.domain.FranchiseSettings;
import com.railcab.franchise.domain.location.Location;
import com.railcab.franchise.support.FakeUamAccess;
import com.railcab.franchise.support.PostgresTestDatabase;
import com.railcab.franchise.support.RecordingAudit;

/** A freshly migrated PostgreSQL with the location and plan stores and services wired the way production wires them. */
abstract class LocationTestSupport {
    static final String A = "org-a";
    static final String B = "org-b";
    static final String ADMIN = "admin-1";

    PostgresTestDatabase db;
    JdbcLocationStore locationStore;
    JdbcFranchisePlanStore planStore;
    RecordingAudit audit;
    FakeUamAccess uam;
    LocationService locationService;
    LocationImportService importService;
    FranchisePlanService planService;

    @BeforeEach
    void wire() {
        db = PostgresTestDatabase.fresh();
        locationStore = new JdbcLocationStore(db.jdbc(), db.transaction(), PostgresTestDatabase.CLOCK);
        planStore = new JdbcFranchisePlanStore(db.jdbc(), PostgresTestDatabase.CLOCK);
        audit = new RecordingAudit();
        uam = new FakeUamAccess();
        locationService = new LocationService(locationStore, audit);
        importService = new LocationImportService(locationStore, audit);
        planService = new FranchisePlanService(planStore, locationStore, uam,
                new FranchiseSettings("RBM", 5, "O", "A", "INR", List.of("IN"), "https://ops.example.com"), audit);
    }

    Location place(String type, String code, String name, Location parent) {
        return locationService.create(A, ADMIN, new LocationUseCase.Command("IN", type, code, name, parent == null ? null : parent.id(), null, null, null));
    }

    /** An own plan for a place, with the given number of agent places. */
    FranchisePlan planAt(String tenant, String app, Location place, int agents) {
        return planService.create(tenant, ADMIN, new PlanCommand(app, null, null, null, null, null, null, agents, new BigDecimal("1000"), null,
                place.id(), null, null));
    }

    /** A type default for a type under a place, or country-wide when {@code under} is null. */
    FranchisePlan typeDefault(String tenant, String app, String type, Location under, int agents, String fee) {
        return planService.create(tenant, ADMIN, new PlanCommand(app, "IN", null, null, null, null, null, agents, new BigDecimal(fee), null, null,
                type, under == null ? null : under.id()));
    }
}
