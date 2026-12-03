package com.railcab.franchise.adapter.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.railcab.franchise.domain.FranchiseException;
import com.railcab.franchise.domain.FranchiseModels.AgentView;
import com.railcab.franchise.domain.FranchiseModels.ApplicationView;
import com.railcab.franchise.domain.FranchiseModels.FranchiseView;
import com.railcab.franchise.support.PostgresTestDatabase;

/** The franchise store on a real PostgreSQL with the service's own migration: what is read, counted and changed, and that organizations stay apart. */
class JdbcFranchiseStoreTest {
    private static final String A = "org-a";
    private static final String B = "org-b";
    private static final String MATRI = "MATRIMONY";
    private static final String RIDE = "RIDE";

    private JdbcFranchiseStore store;
    private PostgresTestDatabase db;

    @BeforeEach
    void setUp() {
        db = PostgresTestDatabase.fresh();
        store = new JdbcFranchiseStore(db.jdbc(), PostgresTestDatabase.CLOCK);
    }

    /** A franchise with 20 Matrimony places at 1 lakh and 30 Ride places at 2 lakh. */
    private void franchise(String id, String tenant, String code, String owner) {
        store.insert(tenant, id, code, owner);
        store.addApplication(tenant, id, MATRI, 20, new BigDecimal("100000.00"), "INR");
        store.addApplication(tenant, id, RIDE, 30, new BigDecimal("200000.00"), "INR");
    }

    @Test
    void aFranchiseIsReadWithEachApplicationsFeeLimitAndUsedPlacesAndTheTotals() {
        franchise("f1", A, "RBM-00001", "owner-1");
        store.recordAgent(A, "f1", "u1", MATRI, null, "Sita", "sita@x.co", null);
        store.recordAgent(A, "f1", "u2", RIDE, "SALES", "Gita", "gita@x.co", "999");

        FranchiseView view = store.find(A, "f1").orElseThrow();

        assertThat(view.code()).isEqualTo("RBM-00001");
        assertThat(view.name()).isEqualTo("RBM-00001");
        assertThat(view.ownerUserId()).isEqualTo("owner-1");
        assertThat(view.status()).isEqualTo("ACTIVE");
        assertThat(view.totalAgentLimit()).isEqualTo(50);
        assertThat(view.totalAgentCount()).isEqualTo(2);
        assertThat(view.applications()).extracting(ApplicationView::applicationCode).containsExactly(MATRI, RIDE);
        assertThat(view.application(MATRI).orElseThrow().fee()).isEqualByComparingTo("100000.00");
        assertThat(view.application(RIDE).orElseThrow().agentCount()).isEqualTo(1);
        assertThat(view.application("matrimony")).isPresent();
    }

    @Test
    void aFranchiseOfAnotherOrganizationIsInvisible() {
        franchise("f1", A, "RBM-00001", "owner-1");

        assertThat(store.find(B, "f1")).isEmpty();
        assertThat(store.findForUpdate(B, "f1")).isEmpty();
        assertThat(store.list(B, null)).isEmpty();
        assertThat(store.findByCode(B, "RBM-00001")).isEmpty();
        assertThat(store.franchiseIdsOf(B, "owner-1")).isEmpty();
        assertThat(store.agents(B, "f1", 10)).isEmpty();
        assertThat(store.hasAgent(B, "f1", MATRI, "u1")).isFalse();
        assertThat(store.countCodesWithPrefix(B, "RBM-")).isZero();
        assertThat(store.codeExists(B, "RBM-00001")).isFalse();
        assertThat(store.updateApplication(B, "f1", MATRI, 99, BigDecimal.ONE)).isFalse();
    }

    @Test
    void theSameCodeIsFreeInAnotherOrganizationButNotTwiceInOne() {
        store.insert(A, "f1", "RBM-00001", "owner-1");
        store.insert(B, "f2", "RBM-00001", "owner-2");

        assertThatThrownBy(() -> store.insert(A, "f3", "rbm-00001", "owner-3")).isInstanceOf(FranchiseException.class)
                .extracting(e -> ((FranchiseException) e).kind()).isEqualTo(FranchiseException.Kind.CONFLICT);
    }

    @Test
    void anApplicationCannotBeAddedTwiceToOneFranchise() {
        franchise("f1", A, "RBM-00001", "owner-1");

        assertThatThrownBy(() -> store.addApplication(A, "f1", MATRI, 5, BigDecimal.TEN, "INR")).isInstanceOf(FranchiseException.class)
                .hasMessageContaining(MATRI);
    }

    @Test
    void listingIsByCodeAndCanBeLimitedToAnOwner() {
        franchise("f2", A, "RBM-00002", "owner-1");
        franchise("f1", A, "RBM-00001", "owner-2");

        assertThat(store.list(A, null)).extracting(FranchiseView::code).containsExactly("RBM-00001", "RBM-00002");
        assertThat(store.list(A, "owner-1")).extracting(FranchiseView::code).containsExactly("RBM-00002");
        assertThat(store.list(A, "nobody")).isEmpty();
    }

    /** The token claim Rider_UAM asks for: only ACTIVE franchises count, so UAM can read "none" as "no active franchise". */
    @Test
    void ofSeveralFranchisesOfAnOrganizationOnlyTheActiveOnesAreTheUsersFranchises() {
        franchise("f1", A, "RBM-00001", "owner-1");
        franchise("f2", A, "RBM-00002", "owner-1");
        franchise("f3", A, "RBM-00003", "owner-1");
        franchise("f4", A, "RBM-00004", "owner-2");
        franchise("f5", A, "RBM-00005", "owner-2");
        store.recordAgent(A, "f4", "owner-1", MATRI, null, "Asha", "asha@x.co", null);
        store.recordAgent(A, "f5", "owner-1", RIDE, null, "Asha", "asha@x.co", null);
        db.jdbc().getJdbcTemplate().update("update franchise set status = 'SUSPENDED' where id in ('f2', 'f5')");
        db.jdbc().getJdbcTemplate().update("update franchise set status = 'CLOSED' where id = 'f3'");

        assertThat(store.franchiseIdsOf(A, "owner-1")).as("owned f1 and agent of f4 are active; f2, f3 and f5 are not")
                .containsExactly("f1", "f4");

        db.jdbc().getJdbcTemplate().update("update franchise set status = 'CLOSED' where id in ('f1', 'f4')");
        assertThat(store.franchiseIdsOf(A, "owner-1")).as("every franchise closed").isEmpty();
    }

    @Test
    void aFranchiseThatIsNotActiveIsNotListedOrFound() {
        franchise("f1", A, "RBM-00001", "owner-1");
        db.jdbc().getJdbcTemplate().update("update franchise set status = 'SUSPENDED'");

        assertThat(store.find(A, "f1")).isEmpty();
        assertThat(store.list(A, null)).isEmpty();
        assertThat(store.findByCode(A, "RBM-00001")).isEmpty();
        assertThat(store.franchiseIdsOf(A, "owner-1")).isEmpty();
    }

    @Test
    void updatingAnApplicationChangesLimitAndFeeOnlyForThatApplication() {
        franchise("f1", A, "RBM-00001", "owner-1");

        assertThat(store.updateApplication(A, "f1", MATRI, 25, new BigDecimal("150000.00"))).isTrue();
        assertThat(store.updateApplication(A, "f1", "FOOD", 25, BigDecimal.ONE)).isFalse();

        FranchiseView view = store.find(A, "f1").orElseThrow();
        assertThat(view.application(MATRI).orElseThrow().agentLimit()).isEqualTo(25);
        assertThat(view.application(MATRI).orElseThrow().fee()).isEqualByComparingTo("150000.00");
        assertThat(view.application(RIDE).orElseThrow().agentLimit()).isEqualTo(30);
    }

    @Test
    void agentsAreListedByNameWithTheirApplicationAndRole() {
        franchise("f1", A, "RBM-00001", "owner-1");
        store.recordAgent(A, "f1", "u2", RIDE, "SALES", "Zara", "z@x.co", "999");
        store.recordAgent(A, "f1", "u1", MATRI, null, "Asha", "a@x.co", null);

        List<AgentView> agents = store.agents(A, "f1", 10);

        assertThat(agents).extracting(AgentView::fullName).containsExactly("Asha", "Zara");
        assertThat(agents.get(1).roleCode()).isEqualTo("SALES");
        assertThat(agents.get(1).phone()).isEqualTo("999");
        assertThat(agents.get(0).userId()).isEqualTo("u1");
        assertThat(store.agents(A, "f1", 1)).hasSize(1);
    }

    @Test
    void thesamePersonCannotTakeTwoPlacesForTheSameApplicationButCanForAnotherOne() {
        franchise("f1", A, "RBM-00001", "owner-1");
        store.recordAgent(A, "f1", "u1", MATRI, null, "Asha", "a@x.co", null);

        assertThatThrownBy(() -> store.recordAgent(A, "f1", "u1", MATRI, null, "Asha", "a@x.co", null))
                .isInstanceOf(FranchiseException.class).hasMessageContaining("already an agent");
        assertThat(store.recordAgent(A, "f1", "u1", RIDE, null, "Asha", "a@x.co", null).applicationCode()).isEqualTo(RIDE);
        assertThat(store.hasAgent(A, "f1", MATRI, "u1")).isTrue();
        assertThat(store.hasAgent(A, "f1", "FOOD", "u1")).isFalse();
    }

    @Test
    void discardingAMemberFreesTheirPlace() {
        franchise("f1", A, "RBM-00001", "owner-1");
        AgentView agent = store.recordAgent(A, "f1", "u1", MATRI, null, "Asha", "a@x.co", null);

        assertThat(store.discardAgent(B, agent.employeeId())).isFalse();
        assertThat(store.find(A, "f1").orElseThrow().application(MATRI).orElseThrow().agentCount()).isEqualTo(1);
        assertThat(store.discardAgent(A, agent.employeeId())).isTrue();
        assertThat(store.find(A, "f1").orElseThrow().application(MATRI).orElseThrow().agentCount()).isZero();
        assertThat(store.hasAgent(A, "f1", MATRI, "u1")).isFalse();
    }

    @Test
    void aRemovedMemberDoesNotUseAPlaceAndIsNotListed() {
        franchise("f1", A, "RBM-00001", "owner-1");
        store.recordAgent(A, "f1", "u1", MATRI, null, "Asha", "a@x.co", null);
        db.jdbc().getJdbcTemplate().update("update franchise_member set status = 'REMOVED'");

        assertThat(store.find(A, "f1").orElseThrow().totalAgentCount()).isZero();
        assertThat(store.agents(A, "f1", 10)).isEmpty();
        assertThat(store.hasAgent(A, "f1", MATRI, "u1")).isFalse();
        assertThat(store.franchiseIdsOf(A, "u1")).isEmpty();
    }

    @Test
    void codesAreFoundIgnoringCaseAndCountedByPrefix() {
        franchise("f1", A, "RBM-00001", "owner-1");
        franchise("f2", A, "XYZ-00001", "owner-1");

        assertThat(store.findByCode(A, "rbm-00001")).map(FranchiseView::unitId).contains("f1");
        assertThat(store.findByCode(A, "RBM-99999")).isEmpty();
        assertThat(store.codeExists(A, "rbm-00001")).isTrue();
        assertThat(store.codeExists(A, "RBM-00002")).isFalse();
        assertThat(store.countCodesWithPrefix(A, "rbm-")).isEqualTo(1);
    }

    @Test
    void theFranchisesOfAPersonAreTheOnesTheyOwnPlusTheOnesTheyWorkForSortedWithoutDuplicates() {
        franchise("f2", A, "RBM-00002", "owner-1");
        franchise("f1", A, "RBM-00001", "owner-2");
        franchise("f3", A, "RBM-00003", "owner-3");
        // owner-1 owns f2 and also works for f1 (twice, for two applications) and for f2.
        store.recordAgent(A, "f1", "owner-1", MATRI, null, "O One", "o@x.co", null);
        store.recordAgent(A, "f1", "owner-1", RIDE, null, "O One", "o@x.co", null);
        store.recordAgent(A, "f2", "owner-1", MATRI, null, "O One", "o@x.co", null);

        assertThat(store.franchiseIdsOf(A, "owner-1")).containsExactly("f1", "f2");
        assertThat(store.franchiseIdsOf(A, "owner-3")).containsExactly("f3");
        assertThat(store.franchiseIdsOf(A, "stranger")).isEmpty();
    }

    @Test
    void findForUpdateLocksTheFranchiseRowUntilTheTransactionEnds() throws Exception {
        franchise("f1", A, "RBM-00001", "owner-1");
        var started = new java.util.concurrent.CountDownLatch(1);
        var release = new java.util.concurrent.CountDownLatch(1);
        var secondGotIt = new java.util.concurrent.atomic.AtomicBoolean();

        Thread first = new Thread(() -> db.transaction().executeWithoutResult(status -> {
            store.findForUpdate(A, "f1");
            started.countDown();
            await(release);
        }));
        first.start();
        started.await();
        Thread second = new Thread(() -> db.transaction().executeWithoutResult(status -> {
            store.findForUpdate(A, "f1");
            secondGotIt.set(true);
        }));
        second.start();

        Thread.sleep(300);
        assertThat(secondGotIt).as("the second transaction waits for the first").isFalse();
        release.countDown();
        first.join(5000);
        second.join(5000);
        assertThat(secondGotIt).isTrue();
    }

    @Test
    void anEmptyAnswerIsAnEmptyOptionalNotAnError() {
        Optional<FranchiseView> none = store.find(A, "missing");

        assertThat(none).isEmpty();
    }

    private static void await(java.util.concurrent.CountDownLatch latch) {
        try {
            latch.await();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    // ---- reservations --------------------------------------------------------------------------------

    private static final java.time.Duration TTL = java.time.Duration.ofMinutes(15);

    @Test
    void aReservationCountsAgainstTheLimitIsNotAnAgentAndIsConfirmedIntoOne() {
        franchise("f1", A, "RBM-00001", "owner-1");

        AgentView reserved = store.reservePlace(A, "f1", MATRI, null, "SALES", "Asha", "asha@x.co", "98", TTL);

        assertThat(reserved.userId()).startsWith("pending-");
        assertThat(store.find(A, "f1").orElseThrow().application(MATRI).orElseThrow().agentCount()).isEqualTo(1);
        assertThat(store.agents(A, "f1", 10)).isEmpty();
        assertThat(store.franchiseIdsOf(A, reserved.userId())).isEmpty();
        assertThat(store.confirmAgent(A, reserved.employeeId(), "u-real")).isTrue();
        assertThat(store.agents(A, "f1", 10)).singleElement().satisfies(a -> {
            assertThat(a.userId()).isEqualTo("u-real");
            assertThat(a.roleCode()).isEqualTo("SALES");
        });
        assertThat(store.find(A, "f1").orElseThrow().application(MATRI).orElseThrow().agentCount()).isEqualTo(1);
        assertThat(store.confirmAgent(A, reserved.employeeId(), "u-real")).as("only a pending member can be confirmed").isFalse();
    }

    @Test
    void anExpiredReservationNoLongerCountsCannotBeConfirmedAndIsRemovedByTheNextReservation() {
        franchise("f1", A, "RBM-00001", "owner-1");
        AgentView stale = store.reservePlace(A, "f1", MATRI, null, null, "Asha", "asha@x.co", null, TTL);
        JdbcFranchiseStore later = new JdbcFranchiseStore(db.jdbc(), java.time.Clock.offset(PostgresTestDatabase.CLOCK, TTL.plusSeconds(1)));

        assertThat(later.find(A, "f1").orElseThrow().application(MATRI).orElseThrow().agentCount()).isZero();
        assertThat(later.confirmAgent(A, stale.employeeId(), "u1")).isFalse();
        later.reservePlace(A, "f1", MATRI, null, null, "Asha", "asha@x.co", null, TTL);

        Integer rows = db.jdbc().getJdbcTemplate().queryForObject("select count(*) from franchise_member", Integer.class);
        assertThat(rows).isEqualTo(1);
    }

    @Test
    void theSamePersonCannotHoldTwoPlacesForOneApplicationButMayForAnotherAndTheEmailCaseDoesNotMatter() {
        franchise("f1", A, "RBM-00001", "owner-1");
        store.reservePlace(A, "f1", MATRI, null, null, "Asha", "asha@x.co", null, TTL);

        assertThatThrownBy(() -> store.reservePlace(A, "f1", MATRI, null, null, "Asha", "ASHA@x.co", null, TTL))
                .isInstanceOf(FranchiseException.class).hasMessageContaining("already an agent");
        assertThatThrownBy(() -> store.reservePlace(A, "f1", MATRI, "u1", null, "Asha", "asha@x.co", null, TTL))
                .isInstanceOf(FranchiseException.class);
        assertThat(store.reservePlace(A, "f1", RIDE, null, null, "Asha", "asha@x.co", null, TTL).applicationCode()).isEqualTo(RIDE);
    }

    @Test
    void confirmingAsALoginThatAlreadyHoldsThePlaceIsAConflictAndOrganizationsStayApart() {
        franchise("f1", A, "RBM-00001", "owner-1");
        store.recordAgent(A, "f1", "u1", MATRI, null, "Asha", "asha@x.co", null);
        AgentView reserved = store.reservePlace(A, "f1", MATRI, null, null, "Other", "other@x.co", null, TTL);

        assertThat(store.confirmAgent(B, reserved.employeeId(), "u9")).as("another organization cannot confirm it").isFalse();
        assertThatThrownBy(() -> store.confirmAgent(A, reserved.employeeId(), "u1")).isInstanceOf(FranchiseException.class)
                .extracting(e -> ((FranchiseException) e).kind()).isEqualTo(FranchiseException.Kind.CONFLICT);
    }

    @Test
    void applicationsInUseAreListedAcrossAllOrganizationsOnceEachSortedAndCodesOnly() {
        franchise("f1", A, "RBM-00001", "owner-1");
        store.insert(B, "f2", "RBM-00001", "owner-2");
        store.addApplication(B, "f2", RIDE, 5, new BigDecimal("1.00"), "INR");

        assertThat(store.applicationCodesInUse()).containsExactly(MATRI, RIDE);
    }

    @Test
    void noFranchisesMeansNoApplicationsInUse() {
        assertThat(store.applicationCodesInUse()).isEmpty();
    }
}
