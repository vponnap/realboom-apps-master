package com.railcab.franchise.adapter.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;

import com.railcab.franchise.domain.FranchiseConstants;
import com.railcab.franchise.domain.FranchiseException;
import com.railcab.franchise.domain.FranchiseModels.FranchiseView;
import com.railcab.franchise.domain.Paging;
import com.railcab.franchise.domain.driver.AddedDriver;
import com.railcab.franchise.domain.driver.DriverFranchiseOption;
import com.railcab.franchise.domain.driver.DriverMember;
import com.railcab.franchise.domain.driver.NewDriver;
import com.railcab.franchise.support.PostgresTestDatabase;

/**
 * Driver memberships on a real PostgreSQL with the service's migrations (V30): idempotent add, one ACTIVE franchise per driver and
 * organization, the city of each franchise, organizations kept apart, and drivers never seen or counted as agents.
 */
class DriverMembershipOnPostgresTest {
    private static final String A = "org-a";
    private static final String B = "org-b";
    private static final String RIDE = FranchiseConstants.DRIVER_APPLICATION_CODE;
    private static final String MATRI = "MATRIMONY";
    private static final Paging.Query PAGE = new Paging.Query(0, 20);

    private PostgresTestDatabase db;
    private JdbcFranchiseStore franchises;
    private JdbcDriverMembershipStore drivers;

    @BeforeEach
    void setUp() {
        db = PostgresTestDatabase.fresh();
        franchises = new JdbcFranchiseStore(db.jdbc(), PostgresTestDatabase.CLOCK);
        drivers = new JdbcDriverMembershipStore(db.jdbc(), PostgresTestDatabase.CLOCK);
    }

    private void franchise(String tenant, String id, String code, String locationId) {
        franchises.insert(tenant, id, code, "owner-" + id);
        franchises.addApplication(tenant, id, RIDE, 2, new BigDecimal("1000.00"), "INR", locationId);
    }

    private void place(String id, String type, String name, String parentId) {
        db.jdbc().update("""
                insert into location (id, country_code, type, code, name, parent_id, active, sort_order, version, created_at, updated_at)
                values (:id, 'IN', :type, :id, :name, :parent, true, 0, 0, now(), now())""",
                new MapSqlParameterSource("id", id).addValue("type", type).addValue("name", name).addValue("parent", parentId));
    }

    private AddedDriver add(String tenant, String franchiseId, String userId, String name) {
        return drivers.addDriver(tenant, new NewDriver(userId, franchiseId, name, "+919000000001", null));
    }

    @Test
    void addingADriverIsIdempotentAndListsThemByName() {
        franchise(A, "f1", "RBM-00001", null);

        AddedDriver first = add(A, "f1", "d1", "Ravi");
        AddedDriver again = add(A, "f1", "d1", "Ravi");
        add(A, "f1", "d2", "Anil");

        assertThat(first.created()).isTrue();
        assertThat(again.created()).isFalse();
        assertThat(again.memberId()).isEqualTo(first.memberId());
        assertThat(again.franchiseId()).isEqualTo("f1");
        Paging.Result<DriverMember> page = drivers.drivers(A, "f1", PAGE);
        assertThat(page.totalElements()).isEqualTo(2);
        assertThat(page.items()).extracting(DriverMember::name).containsExactly("Anil", "Ravi");
        DriverMember ravi = page.items().get(1);
        assertThat(ravi.email()).as("a driver may have no email").isNull();
        assertThat(ravi.phone()).isEqualTo("+919000000001");
        assertThat(ravi.onboardedAt()).isEqualTo(PostgresTestDatabase.NOW);
        assertThat(drivers.drivers(A, "f1", new Paging.Query(1, 1)).items()).extracting(DriverMember::name).containsExactly("Ravi");
    }

    @Test
    void aDriverActiveInAnotherFranchiseOfTheOrganizationIsAConflictButAnotherOrganizationIsFree() {
        franchise(A, "f1", "RBM-00001", null);
        franchise(A, "f2", "RBM-00002", null);
        franchise(B, "f3", "RBM-00001", null);
        add(A, "f1", "d1", "Ravi");

        assertThatThrownBy(() -> add(A, "f2", "d1", "Ravi")).isInstanceOf(FranchiseException.class)
                .extracting(e -> ((FranchiseException) e).kind()).isEqualTo(FranchiseException.Kind.CONFLICT);
        assertThat(add(B, "f3", "d1", "Ravi").created()).isTrue();
        assertThat(drivers.drivers(A, "f2", PAGE).totalElements()).isZero();
    }

    @Test
    void theDatabaseItselfRefusesASecondActiveDriverMembershipInOneOrganization() {
        franchise(A, "f1", "RBM-00001", null);
        franchise(A, "f2", "RBM-00002", null);
        add(A, "f1", "d1", "Ravi");

        assertThatThrownBy(() -> db.jdbc().getJdbcTemplate().update("""
                insert into franchise_member (id, tenant_id, franchise_id, user_id, member_type, application_code, status, name, onboarded_at)
                values ('x', 'org-a', 'f2', 'd1', 'DRIVER', 'BESTRIDE_RIDER_APP', 'ACTIVE', 'Ravi', now())"""))
                .isInstanceOf(DuplicateKeyException.class);
    }

    @Test
    void removingADriverEndsOnlyThatOrganizationsMembershipAndFreesTheDriverForAnotherFranchise() {
        franchise(A, "f1", "RBM-00001", null);
        franchise(A, "f2", "RBM-00002", null);
        add(A, "f1", "d1", "Ravi");

        assertThat(drivers.removeDriver(B, "f1", "d1")).as("another organization cannot end it").isFalse();
        assertThat(drivers.removeDriver(A, "f2", "d1")).as("not a driver of that franchise").isFalse();
        assertThat(drivers.activeFranchiseOfDriver(A, "d1")).isPresent();

        assertThat(drivers.removeDriver(A, "f1", "d1")).isTrue();
        assertThat(drivers.removeDriver(A, "f1", "d1")).as("already ended").isFalse();
        assertThat(drivers.activeFranchiseOfDriver(A, "d1")).isEmpty();
        assertThat(drivers.drivers(A, "f1", PAGE).totalElements()).isZero();
        assertThat(add(A, "f2", "d1", "Ravi").created()).isTrue();
    }

    @Test
    void aRemovedDriverCanJoinAgainAndTheFranchiseOfADriverIsOnlyAnActiveOne() {
        franchise(A, "f1", "RBM-00001", null);
        franchise(A, "f2", "RBM-00002", null);
        AddedDriver first = add(A, "f1", "d1", "Ravi");
        assertThat(drivers.activeFranchiseOfDriver(A, "d1")).get()
                .satisfies(f -> {
                    assertThat(f.franchiseId()).isEqualTo("f1");
                    assertThat(f.code()).isEqualTo("RBM-00001");
                    assertThat(f.memberSince()).isEqualTo(PostgresTestDatabase.NOW);
                });

        db.jdbc().getJdbcTemplate().update("update franchise_member set status = 'REMOVED' where id = ?", first.memberId());
        assertThat(drivers.activeFranchiseOfDriver(A, "d1")).isEmpty();
        assertThat(add(A, "f2", "d1", "Ravi").created()).isTrue();

        franchises.setStatus(A, "f2", FranchiseConstants.STATUS_SUSPENDED);
        assertThat(drivers.activeFranchiseOfDriver(A, "d1")).as("a suspended franchise is not the driver's franchise").isEmpty();
        assertThat(drivers.activeFranchiseOfDriver(B, "d1")).isEmpty();
    }

    @Test
    void optionsGiveEachFranchiseItsCityByCityNameThenCode() {
        place("ap", "STATE", "Andhra Pradesh", null);
        place("krishna", "DISTRICT", "Krishna", "ap");
        place("vja", "CITY", "Vijayawada", "krishna");
        place("ward-12", "WARD", "Ward 12", "vja");
        place("guntur-d", "DISTRICT", "Guntur District", "ap");
        place("tenali", "MUNICIPALITY", "Tenali", "guntur-d");
        franchise(A, "f-ward", "RBM-00003", "ward-12");
        franchise(A, "f-city", "RBM-00002", "vja");
        franchise(A, "f-district", "RBM-00001", "krishna");
        franchise(A, "f-muni", "RBM-00004", "tenali");
        franchise(A, "f-none", "RBM-00005", null);
        franchises.insert(A, "f-matri", "RBM-00006", "owner-x");
        franchises.addApplication(A, "f-matri", MATRI, 2, BigDecimal.ONE, "INR");
        franchise(A, "f-closed", "RBM-00007", "vja");
        franchises.setStatus(A, "f-closed", FranchiseConstants.STATUS_CLOSED);
        franchise(B, "f-other", "RBM-00008", "vja");

        assertThat(drivers.franchiseOptions(A, RIDE, 100)).containsExactly(
                new DriverFranchiseOption("f-district", "RBM-00001", "krishna", "Krishna"),
                new DriverFranchiseOption("f-muni", "RBM-00004", "tenali", "Tenali"),
                new DriverFranchiseOption("f-city", "RBM-00002", "vja", "Vijayawada"),
                new DriverFranchiseOption("f-ward", "RBM-00003", "vja", "Vijayawada"),
                new DriverFranchiseOption("f-none", "RBM-00005", null, null));
        assertThat(drivers.franchiseOptions(A, RIDE, 2)).hasSize(2);
        assertThat(drivers.franchiseOptions(B, RIDE, 100)).extracting(DriverFranchiseOption::franchiseId).containsExactly("f-other");
        assertThat(drivers.franchiseOptions("org-c", RIDE, 100)).isEmpty();
    }

    @Test
    void anOrganizationSeesNoneOfAnotherOrganizationsDrivers() {
        franchise(A, "f1", "RBM-00001", null);
        add(A, "f1", "d1", "Ravi");

        assertThat(drivers.drivers(B, "f1", PAGE).items()).isEmpty();
        assertThat(drivers.drivers(B, "f1", PAGE).totalElements()).isZero();
        assertThat(drivers.activeFranchiseOfDriver(B, "d1")).isEmpty();
    }

    @Test
    void aDriverIsNeverAnAgentNorFranchiseStaffNorUsesAPlace() {
        franchise(A, "f1", "RBM-00001", null);
        franchises.recordAgent(A, "f1", "agent-1", RIDE, null, "Sita", "sita@x.co", null);
        add(A, "f1", "d1", "Ravi");
        // the same person may be an agent and a driver of one franchise
        add(A, "f1", "agent-1", "Sita");

        FranchiseView view = franchises.find(A, "f1").orElseThrow();
        assertThat(view.totalAgentCount()).as("drivers use no agent place").isEqualTo(1);
        assertThat(view.application(RIDE).orElseThrow().agentCount()).isEqualTo(1);
        assertThat(franchises.agents(A, "f1", 10)).extracting(a -> a.userId()).containsExactly("agent-1");
        assertThat(franchises.members(A, "f1", null, PAGE).items()).extracting(m -> m.userId()).containsExactly("agent-1");
        assertThat(franchises.members(A, "f1", null, PAGE).totalElements()).isEqualTo(1);
        assertThat(franchises.hasAgent(A, "f1", RIDE, "d1")).isFalse();
        assertThat(franchises.wasPlacedIn(A, "f1", "d1")).isFalse();
        assertThat(franchises.franchiseIdsOf(A, "d1")).as("a driver is not franchise staff").isEmpty();
        assertThat(franchises.roleFranchiseIdsOf(A, "d1").agent()).isEmpty();
        assertThat(franchises.franchiseIdsOf(A, "agent-1")).containsExactly("f1");

        String driverMemberId = drivers.drivers(A, "f1", PAGE).items().stream().filter(d -> d.userId().equals("d1")).findFirst()
                .orElseThrow().memberId();
        assertThat(franchises.removeAgent(A, "f1", driverMemberId)).isFalse();
        assertThat(franchises.discardAgent(A, driverMemberId)).isFalse();
        assertThat(franchises.confirmAgent(A, driverMemberId, "d1")).isFalse();
        assertThat(drivers.drivers(A, "f1", PAGE).totalElements()).isEqualTo(2);
    }

    @Test
    void anAgentEmailRuleDoesNotApplyToDriversAndAgentsStillCannotShareAnEmail() {
        franchise(A, "f1", "RBM-00001", null);
        drivers.addDriver(A, new NewDriver("d1", "f1", "Ravi", null, "same@x.co"));
        drivers.addDriver(A, new NewDriver("d2", "f1", "Raju", null, "same@x.co"));
        franchises.recordAgent(A, "f1", "agent-1", RIDE, null, "Sita", "same@x.co", null);

        assertThatThrownBy(() -> franchises.recordAgent(A, "f1", "agent-2", RIDE, null, "Gita", "SAME@x.co", null))
                .isInstanceOf(FranchiseException.class);
        assertThat(drivers.drivers(A, "f1", PAGE).totalElements()).isEqualTo(2);
    }
}
