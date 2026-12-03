package com.railcab.franchise.application;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.railcab.franchise.domain.FranchiseConstants;
import com.railcab.franchise.domain.FranchiseSettings;
import com.railcab.franchise.support.FakeUamAccess;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;

/** A new application gets its owner and agent roles on the next run, without waiting for a franchise to use it. */
class FranchiseRoleReconcilerTest {
    private FakeUamAccess uam;
    private SimpleMeterRegistry meters;
    private FranchiseRoleReconciler reconciler;

    @BeforeEach
    void setUp() {
        uam = new FakeUamAccess();
        uam.applications.clear();
        meters = new SimpleMeterRegistry();
        reconciler = new FranchiseRoleReconciler(uam, new FranchiseSettings("RBM", 5, "FRANCHISE_OWNER", "FRANCHISE_AGENT", "INR"), meters);
    }

    @Test
    void everyActiveApplicationGetsItsOwnerAndAgentRoleWithTheFullPrivilegeSetsEvenWithoutAFranchise() {
        uam.applications.addAll(Set.of("MATRIMONY", "RIDE"));
        assertThat(reconciler.reconcileOnce()).isEqualTo(2);
        assertThat(uam.ensuredRoles).containsOnlyKeys("FRANCHISE_OWNER_MATRIMONY", "FRANCHISE_AGENT_MATRIMONY",
                "FRANCHISE_OWNER_RIDE", "FRANCHISE_AGENT_RIDE");
        assertThat(uam.ensuredRoles.get("FRANCHISE_OWNER_RIDE")).isEqualTo(FranchiseConstants.OWNER_ROLE_PRIVILEGES);
        assertThat(uam.ensuredRoles.get("FRANCHISE_AGENT_RIDE")).isEqualTo(FranchiseConstants.AGENT_ROLE_PRIVILEGES).isNotEmpty();
    }

    @Test
    void aNewApplicationIsPickedUpOnTheNextRunAndTheOnesAlreadyDoneAreNotAskedAboutAgain() {
        uam.applications.add("MATRIMONY");
        reconciler.reconcileOnce();
        int callsAfterFirstRun = uam.ensureCalls.size();
        assertThat(reconciler.reconcileOnce()).isZero();
        assertThat(uam.ensureCalls).hasSize(callsAfterFirstRun);
        uam.applications.add("TRAIN");
        assertThat(reconciler.reconcileOnce()).isEqualTo(1);
        assertThat(uam.ensuredRoles).containsKeys("FRANCHISE_OWNER_TRAIN", "FRANCHISE_AGENT_TRAIN");
        assertThat(uam.ensureCalls).hasSize(callsAfterFirstRun + 2);
    }

    @Test
    void aUamThatIsDownIsCountedNotThrownAndTheNextRunMakesTheRoles() {
        uam.applications.add("MATRIMONY");
        uam.down = true;
        assertThat(reconciler.reconcileOnce()).isZero();
        assertThat(meters.counter(FranchiseConstants.ROLE_RECONCILE_FAILURE_METRIC).count()).isEqualTo(1.0);
        assertThat(uam.ensuredRoles).isEmpty();
        uam.down = false;
        assertThat(reconciler.reconcileOnce()).isEqualTo(1);
        assertThat(uam.ensuredRoles).containsKeys("FRANCHISE_OWNER_MATRIMONY", "FRANCHISE_AGENT_MATRIMONY");
    }

    @Test
    void noApplicationsMeansNothingToDo() {
        assertThat(reconciler.reconcileOnce()).isZero();
        assertThat(uam.ensureCalls).isEmpty();
        assertThat(meters.counter(FranchiseConstants.ROLE_RECONCILE_FAILURE_METRIC).count()).isZero();
    }

    @Test
    void theScheduledEntryPointRunsTheSameWork() {
        uam.applications.add("FOOD");
        reconciler.run();
        assertThat(uam.ensuredRoles).containsKeys("FRANCHISE_OWNER_FOOD", "FRANCHISE_AGENT_FOOD");
    }
}
