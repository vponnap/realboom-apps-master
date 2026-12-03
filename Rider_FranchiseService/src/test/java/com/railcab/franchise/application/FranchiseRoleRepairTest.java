package com.railcab.franchise.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.railcab.franchise.domain.FranchiseConstants;
import com.railcab.franchise.domain.FranchiseSettings;
import com.railcab.franchise.domain.FranchiseStore;
import com.railcab.franchise.support.FakeUamAccess;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;

/** The repair of roles an older release created empty: every application in use is ensured, and a UAM that is down never breaks start-up. */
class FranchiseRoleRepairTest {
    private FranchiseStore store;
    private FakeUamAccess uam;
    private SimpleMeterRegistry meters;
    private FranchiseRoleRepair repair;

    @BeforeEach
    void setUp() {
        store = mock(FranchiseStore.class);
        uam = new FakeUamAccess();
        meters = new SimpleMeterRegistry();
        repair = new FranchiseRoleRepair(store, uam, new FranchiseSettings("RBM", 5, "FRANCHISE_OWNER", "FRANCHISE_AGENT", "INR"), meters);
    }

    @Test
    void everyApplicationInUseGetsItsOwnerAndAgentRoleWithTheFullPrivilegeSets() {
        when(store.applicationCodesInUse()).thenReturn(List.of("MATRIMONY", "RIDE"));

        assertThat(repair.repairAll()).isEqualTo(2);

        assertThat(uam.ensuredRoles).containsOnlyKeys("FRANCHISE_OWNER_MATRIMONY", "FRANCHISE_AGENT_MATRIMONY",
                "FRANCHISE_OWNER_RIDE", "FRANCHISE_AGENT_RIDE");
        assertThat(uam.ensuredRoles.get("FRANCHISE_OWNER_RIDE")).isEqualTo(FranchiseConstants.OWNER_ROLE_PRIVILEGES);
        assertThat(uam.ensuredRoles.get("FRANCHISE_AGENT_RIDE")).isEqualTo(FranchiseConstants.AGENT_ROLE_PRIVILEGES).isNotEmpty();
    }

    @Test
    void repairingTwiceIsHarmlessAndLeavesTheSameResult() {
        when(store.applicationCodesInUse()).thenReturn(List.of("MATRIMONY"));

        repair.repairAll();
        repair.repairAll();

        assertThat(uam.ensureCalls).hasSize(4);
        assertThat(uam.ensuredRoles.get("FRANCHISE_AGENT_MATRIMONY")).isEqualTo(FranchiseConstants.AGENT_ROLE_PRIVILEGES);
    }

    @Test
    void aUamThatIsDownIsLoggedAndCountedNotThrownAndNothingIsRepaired() {
        when(store.applicationCodesInUse()).thenReturn(List.of("MATRIMONY", "RIDE"));
        uam.down = true;

        assertThat(repair.repairAll()).isZero();

        assertThat(meters.counter(FranchiseConstants.ROLE_REPAIR_FAILURE_METRIC).count()).isEqualTo(2.0);
    }

    @Test
    void aDatabaseFailureReadingTheApplicationsIsAlsoTolerated() {
        when(store.applicationCodesInUse()).thenThrow(new IllegalStateException("db down"));

        assertThat(repair.repairAll()).isZero();

        assertThat(meters.counter(FranchiseConstants.ROLE_REPAIR_FAILURE_METRIC).count()).isEqualTo(1.0);
    }

    @Test
    void noFranchisesMeansNothingToRepair() {
        when(store.applicationCodesInUse()).thenReturn(List.of());

        assertThat(repair.repairAll()).isZero();
        assertThat(uam.ensureCalls).isEmpty();
    }

    @Test
    void theRolePrivilegeSetsCarryNoPlatformWideMoneyRuleOrApprovalPower() {
        List<String> forbidden = List.of("PAYOUT_REQUEST_LIST", "PAYOUT_APPROVE_UPDATE", "PAYOUT_RULE_CREATE", "PAYOUT_RULE_UPDATE", "LEDGER_ENTRY_LIST", "COMMISSION_STATEMENT_READ",
                "FRANCHISE_LIST", "FRANCHISE_CREATE");
        assertThat(FranchiseConstants.OWNER_ROLE_PRIVILEGES).doesNotContainAnyElementsOf(forbidden);
        assertThat(FranchiseConstants.AGENT_ROLE_PRIVILEGES).doesNotContainAnyElementsOf(forbidden);
        for (String privilege : FranchiseConstants.OWNER_ROLE_PRIVILEGES) {
            if (!"FRANCHISE_AGENT_DEAL_UPDATE".equals(privilege)) {
                assertThat(privilege).doesNotContain("UPDATE");
            }
            assertThat(privilege).doesNotContain("APPROVE").doesNotContain("RULE").doesNotContain("PLAN");
        }
        assertThat(FranchiseConstants.OWNER_ROLE_PRIVILEGES).containsAll(FranchiseConstants.AGENT_ROLE_PRIVILEGES);
    }
}
