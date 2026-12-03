package com.railcab.franchise.adapter.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.Map;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

import com.railcab.franchise.application.FranchisePlanService;
import com.railcab.franchise.domain.FranchiseModels.FranchisePlan;
import com.railcab.franchise.domain.FranchiseSettings;
import com.railcab.franchise.domain.location.LocationCodes;
import com.railcab.franchise.domain.location.LocationType;
import com.railcab.franchise.domain.plan.PlanScope;
import com.railcab.franchise.domain.plan.ResolutionRule;
import com.railcab.franchise.support.FakeUamAccess;
import com.railcab.franchise.support.PostgresTestDatabase;
import com.railcab.franchise.support.RecordingAudit;

/** V4 turns the first release's plans (country, state, district code, typed city) into places and links the plans, without losing any. */
class LocationMigrationTest {

    private static void insertPlan(JdbcTemplate jdbc, String id, String tenant, String app, String country, String state, String stateName, String city,
                                   String district) {
        jdbc.update("insert into franchise_plan (id, tenant_id, application_code, country_code, country_name, state_code, state_name, city, district_code,"
                + " agent_limit, fee, currency, created_at, updated_at) values (?, ?, ?, ?, ?, ?, ?, ?, ?, 20, 1000.00, 'INR', now(), now())",
                id, tenant, app, country, country.isEmpty() ? "" : "India", state, stateName, city, district);
    }

    private PostgresTestDatabase legacyDatabase() {
        PostgresTestDatabase db = PostgresTestDatabase.fresh();
        Flyway old = Flyway.configure().dataSource(db.dataSource()).locations("classpath:db/migration").cleanDisabled(false).target("3").load();
        old.clean();
        old.migrate();
        return db;
    }

    private void migrate(PostgresTestDatabase db) {
        Flyway.configure().dataSource(db.dataSource()).locations("classpath:db/migration").load().migrate();
    }

    @Test
    void everyKindOfOldPlanKeepsWorkingAndIsLinkedToAPlace() {
        PostgresTestDatabase db = legacyDatabase();
        JdbcTemplate jdbc = db.jdbc().getJdbcTemplate();
        insertPlan(jdbc, "general", "org-a", "MATRIMONY", "", "", "", "", "");
        insertPlan(jdbc, "country", "org-a", "MATRIMONY", "IN", "", "", "", "");
        insertPlan(jdbc, "state", "org-a", "MATRIMONY", "IN", "AP", "Andhra Pradesh", "", "");
        insertPlan(jdbc, "district", "org-a", "MATRIMONY", "IN", "AP", "Andhra Pradesh", "Visakhapatnam", "101");
        insertPlan(jdbc, "city", "org-a", "MATRIMONY", "IN", "AP", "Andhra Pradesh", "Port Blair!", "");
        insertPlan(jdbc, "city-no-state", "org-a", "MATRIMONY", "IN", "", "", "Delhi", "");
        insertPlan(jdbc, "district-no-state", "org-a", "MATRIMONY", "IN", "", "", "Somewhere", "77");
        insertPlan(jdbc, "state-b", "org-b", "MATRIMONY", "IN", " ap ", "", "", "");
        insertPlan(jdbc, "other-district", "org-a", "MATRIMONY", "IN", "TS", "Telangana", "Hyderabad", "101");
        insertPlan(jdbc, "unicode-city", "org-a", "MATRIMONY", "IN", "AP", "Andhra Pradesh", "విశాఖ", "");

        migrate(db);

        Map<String, Map<String, Object>> plans = new java.util.HashMap<>();
        jdbc.queryForList("select * from franchise_plan").forEach(row -> plans.put((String) row.get("id"), row));
        assertThat(plans).hasSize(10);
        assertThat(plans.get("general")).containsEntry("plan_scope", "GENERAL").containsEntry("location_id", null);
        assertThat(plans.get("country")).containsEntry("plan_scope", "COUNTRY").containsEntry("location_id", null);
        assertThat(location(jdbc, plans.get("state"))).containsEntry("type", "STATE").containsEntry("code", "AP").containsEntry("name", "Andhra Pradesh");
        assertThat(location(jdbc, plans.get("district"))).containsEntry("type", "DISTRICT").containsEntry("code", "AP-101")
                .containsEntry("name", "Visakhapatnam");
        assertThat(parentOf(jdbc, plans.get("district"))).containsEntry("code", "AP");
        assertThat(location(jdbc, plans.get("city"))).containsEntry("type", "CITY").containsEntry("code", "PORT-BLAIR-AP").containsEntry("name", "Port Blair!");
        assertThat(parentOf(jdbc, plans.get("city"))).containsEntry("code", "AP");
        assertThat(location(jdbc, plans.get("city-no-state"))).containsEntry("code", "DELHI").containsEntry("parent_id", null);
        assertThat(location(jdbc, plans.get("district-no-state"))).containsEntry("type", "DISTRICT").containsEntry("code", "77");
        assertThat(location(jdbc, plans.get("state-b"))).containsEntry("code", "AP");
        assertThat(plans.get("state").get("location_id")).isEqualTo(plans.get("state-b").get("location_id"));
        // The same district code in two states is two places.
        assertThat(location(jdbc, plans.get("other-district"))).containsEntry("code", "TS-101").containsEntry("type", "DISTRICT");
        assertThat(plans.get("unicode-city").get("location_id")).isNotNull();
        // The old columns are untouched.
        assertThat(plans.get("district")).containsEntry("city", "Visakhapatnam").containsEntry("district_code", "101").containsEntry("state_code", "AP");

        // Every city, district and state the plans named exists exactly once.
        assertThat(jdbc.queryForObject("select count(*) from location where type = 'STATE'", Long.class)).isEqualTo(2);
        assertThat(jdbc.queryForObject("select count(*) from location where type = 'DISTRICT'", Long.class)).isEqualTo(3);
        assertThat(jdbc.queryForObject("select count(*) from location where type = 'CITY'", Long.class)).isEqualTo(3);
        assertThat(jdbc.queryForObject("select count(*) from location where not active", Long.class)).isZero();
    }

    private static Map<String, Object> location(JdbcTemplate jdbc, Map<String, Object> plan) {
        assertThat(plan.get("plan_scope")).isEqualTo("PLACE");
        return jdbc.queryForMap("select * from location where id = ?", plan.get("location_id"));
    }

    private static Map<String, Object> parentOf(JdbcTemplate jdbc, Map<String, Object> plan) {
        return jdbc.queryForMap("select p.* from location l join location p on p.id = l.parent_id where l.id = ?", plan.get("location_id"));
    }

    @Test
    void theServiceReadsMigratedPlansAndTheCodesTheMigrationMadeAgreeWithTheJavaRules() {
        PostgresTestDatabase db = legacyDatabase();
        JdbcTemplate jdbc = db.jdbc().getJdbcTemplate();
        insertPlan(jdbc, "district", "org-a", "MATRIMONY", "IN", "AP", "Andhra Pradesh", "Visakhapatnam", "101");
        insertPlan(jdbc, "city", "org-a", "MATRIMONY", "IN", "AP", "Andhra Pradesh", "Port Blair!", "");
        insertPlan(jdbc, "general", "org-a", "MATRIMONY", "", "", "", "", "");
        insertPlan(jdbc, "country", "org-a", "MATRIMONY", "IN", "", "", "", "");
        insertPlan(jdbc, "unicode", "org-a", "MATRIMONY", "IN", "AP", "Andhra Pradesh", "విశాఖ", "");
        migrate(db);
        JdbcLocationStore locations = new JdbcLocationStore(db.jdbc(), db.transaction(), PostgresTestDatabase.CLOCK);
        FranchisePlanService service = new FranchisePlanService(new JdbcFranchisePlanStore(db.jdbc(), PostgresTestDatabase.CLOCK), locations, new FakeUamAccess(),
                new FranchiseSettings("RBM", 5, "O", "A", "INR"), new RecordingAudit());

        List<FranchisePlan> plans = service.plans("org-a").plans();

        assertThat(plans).hasSize(5);
        FranchisePlan district = plans.stream().filter(p -> p.id().equals("district")).findFirst().orElseThrow();
        assertThat(district.scope()).isEqualTo(PlanScope.PLACE);
        assertThat(district.districtCode()).isEqualTo("101");
        assertThat(district.districtName()).isEqualTo("Visakhapatnam");
        assertThat(district.stateName()).isEqualTo("Andhra Pradesh");
        assertThat(district.city()).isEqualTo("Visakhapatnam");
        assertThat(district.chain()).extracting(r -> r.type()).containsExactly(LocationType.STATE, LocationType.DISTRICT);
        assertThat(plans.stream().filter(p -> p.id().equals("general")).findFirst().orElseThrow().scope()).isEqualTo(PlanScope.GENERAL);
        assertThat(plans.stream().filter(p -> p.id().equals("country")).findFirst().orElseThrow().scope()).isEqualTo(PlanScope.COUNTRY);

        // The SQL and Java rules for a place's code agree, so the old API finds the place the migration made.
        for (String[] named : new String[][]{{"Port Blair!", "AP"}, {"విశాఖ", "AP"}}) {
            assertThat(locations.findByKey(new com.railcab.franchise.domain.location.LocationStore.Key("IN", LocationType.CITY,
                    LocationCodes.city(named[0], named[1])))).as(named[0]).isPresent();
        }
        assertThat(locations.findByKey(new com.railcab.franchise.domain.location.LocationStore.Key("IN", LocationType.DISTRICT,
                LocationCodes.district("AP", "101")))).isPresent();
        // Resolving a migrated district falls back to its own plan.
        String districtId = district.locationId();
        assertThat(service.resolve("org-a", "MATRIMONY", districtId).rule()).isEqualTo(ResolutionRule.OWN);
        assertThat(service.plans("org-b").plans()).isEmpty();
    }

    @Test
    void theDataPartOfTheMigrationCanBeRunAgainWithoutChangingAnything() throws Exception {
        PostgresTestDatabase db = legacyDatabase();
        JdbcTemplate jdbc = db.jdbc().getJdbcTemplate();
        insertPlan(jdbc, "state", "org-a", "MATRIMONY", "IN", "AP", "Andhra Pradesh", "", "");
        insertPlan(jdbc, "district", "org-a", "MATRIMONY", "IN", "AP", "Andhra Pradesh", "Visakhapatnam", "101");
        insertPlan(jdbc, "city", "org-a", "MATRIMONY", "IN", "AP", "Andhra Pradesh", "Vizag", "");
        migrate(db);
        List<Map<String, Object>> locationsBefore = jdbc.queryForList("select id, code, parent_id from location order by id");
        List<Map<String, Object>> plansBefore = jdbc.queryForList("select id, plan_scope, location_id from franchise_plan order by id");
        String sql;
        try (var in = getClass().getResourceAsStream("/db/migration/V4__franchise_locations.sql")) {
            sql = new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
        }

        jdbc.execute(sql.substring(sql.indexOf("-- ---- Data"), sql.indexOf("-- ---- Constraints")));

        assertThat(jdbc.queryForList("select id, code, parent_id from location order by id")).isEqualTo(locationsBefore);
        assertThat(jdbc.queryForList("select id, plan_scope, location_id from franchise_plan order by id")).isEqualTo(plansBefore);
    }

    @Test
    void anEmptyDatabaseMigratesAndTheConstraintsRejectInconsistentPlans() {
        PostgresTestDatabase db = PostgresTestDatabase.fresh();
        JdbcTemplate jdbc = db.jdbc().getJdbcTemplate();

        assertThat(jdbc.queryForObject("select count(*) from location", Long.class)).isZero();
        assertThatThrownBy(() -> jdbc.update("insert into franchise_plan (id, tenant_id, application_code, agent_limit, fee, currency, plan_scope, created_at,"
                + " updated_at) values ('x', 't', 'APP', 1, 1, 'INR', 'PLACE', now(), now())")).hasMessageContaining("ck_franchise_plan_place");
        assertThatThrownBy(() -> jdbc.update("insert into franchise_plan (id, tenant_id, application_code, agent_limit, fee, currency, plan_scope, created_at,"
                + " updated_at) values ('y', 't', 'APP', 1, 1, 'INR', 'TYPE_DEFAULT', now(), now())")).hasMessageContaining("ck_franchise_plan_type_default");
        assertThatThrownBy(() -> jdbc.update("insert into location (id, country_code, type, code, name, active, created_at, updated_at)"
                + " values ('l', 'IN', 'GALAXY', 'c', 'n', true, now(), now())")).hasMessageContaining("ck_location_type");
        assertThatThrownBy(() -> jdbc.update("insert into location (id, country_code, type, code, name, parent_id, active, created_at, updated_at)"
                + " values ('self', 'IN', 'CITY', 'c', 'n', 'self', true, now(), now())")).hasMessageContaining("ck_location_not_own_parent");
    }
}
