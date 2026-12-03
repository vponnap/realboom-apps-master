package com.rider.workflowservice.service;

import com.rider.workflowservice.security.AuthPrincipal;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TaskAccessTest {

    private static final AuthPrincipal ALICE = new AuthPrincipal("alice", "ADMIN", List.of("ADMIN"));
    private static final AuthPrincipal BOB = new AuthPrincipal("bob", "ADMIN", List.of("ADMIN"));
    private static final AuthPrincipal SERVICE = new AuthPrincipal("rider-onboarding-service", "SERVICE", List.of());
    private static final AuthPrincipal ROOT = AuthPrincipal.elevated("root", "ADMIN", List.of("ADMIN", "SUPER_ADMIN"));

    @Test
    void anAssignedTaskIsForItsAssigneeOnly() {
        assertTrue(TaskAccess.canAct(ALICE, "alice", List.of(), List.of()));
        assertFalse(TaskAccess.canAct(BOB, "alice", List.of(), List.of()));
    }

    @Test
    void aTaskOfferedToUsersIsForThoseUsersOnly() {
        assertTrue(TaskAccess.canAct(ALICE, null, List.of("alice", "carol"), List.of()));
        assertFalse(TaskAccess.canAct(BOB, null, List.of("alice", "carol"), List.of()));
    }

    @Test
    void aTaskWithNoAssigneeOrCandidatesIsOpenToEveryone() {
        assertTrue(TaskAccess.canAct(BOB, null, List.of(), List.of()));
        assertTrue(TaskAccess.canAct(BOB, " ", null, List.of()));
    }

    @Test
    void aServiceAndASuperAdminMayAlwaysAct() {
        assertTrue(TaskAccess.canAct(SERVICE, "alice", List.of(), List.of()));
        assertTrue(TaskAccess.canAct(ROOT, "alice", List.of(), List.of()));
        assertTrue(TaskAccess.canAct(ROOT, null, List.of("alice"), List.of()));
    }

    @Test
    void theSuperAdminRoleIsFoundInTheFullRoleList() {
        assertTrue(ROOT.isElevated());
        assertFalse(ALICE.isElevated());
        assertTrue(AuthPrincipal.elevated("x", "SUPER_ADMIN", null).isElevated());
    }

    @Test
    void onlyAPersonMayClaimAndOnlyATaskTheyMayHave() {
        assertFalse(TaskAccess.canClaim(SERVICE, null, List.of(), List.of()));
        assertTrue(TaskAccess.canClaim(ALICE, null, List.of("alice"), List.of()));
        assertFalse(TaskAccess.canClaim(BOB, null, List.of("alice"), List.of()));
        assertTrue(TaskAccess.canClaim(BOB, null, List.of(), List.of()));
        assertTrue(TaskAccess.canClaim(ROOT, null, List.of("alice"), List.of()));
        assertFalse(TaskAccess.canClaim(BOB, "alice", List.of(), List.of()));
    }

    @Test
    void aTaskOfferedToARoleIsForTheHoldersOfThatRole() {
        AuthPrincipal reviewer = new AuthPrincipal("dave", "USER", List.of("USER", "KYC_REVIEWER"));
        assertTrue(TaskAccess.canAct(reviewer, null, List.of(), List.of("KYC_REVIEWER", "MANAGER")));
        assertFalse(TaskAccess.canAct(BOB, null, List.of(), List.of("KYC_REVIEWER", "MANAGER")));
        assertTrue(TaskAccess.canClaim(reviewer, null, List.of(), List.of("KYC_REVIEWER")));
        assertFalse(TaskAccess.canClaim(BOB, null, List.of(), List.of("KYC_REVIEWER")));
    }

    @Test
    void usersAndRolesOnTheSameTaskAreAlternatives() {
        AuthPrincipal reviewer = new AuthPrincipal("dave", "KYC_REVIEWER", List.of());
        assertTrue(TaskAccess.canAct(reviewer, null, List.of("carol"), List.of("KYC_REVIEWER")));
        assertTrue(TaskAccess.canAct(new AuthPrincipal("carol", "USER", List.of()), null, List.of("carol"), List.of("KYC_REVIEWER")));
        assertFalse(TaskAccess.canAct(BOB, null, List.of("carol"), List.of("KYC_REVIEWER")));
    }

    @Test
    void theViewParameterFallsBackToAll() {
        assertEquals(TaskView.MINE, TaskView.parse("mine"));
        assertEquals(TaskView.UNASSIGNED, TaskView.parse(" UNASSIGNED "));
        assertEquals(TaskView.ALL, TaskView.parse(null));
        assertEquals(TaskView.ALL, TaskView.parse("nonsense"));
    }

    @Test
    void theMakerOfAFourEyesRequestIsBarredWhateverTheirRoles() {
        java.util.Map<String, Object> on = java.util.Map.of("fourEyes", true, "makerId", "root");
        assertTrue(TaskAccess.isBarredByFourEyes(ROOT, on), "a super admin maker too");
        assertTrue(TaskAccess.isBarredByFourEyes(new AuthPrincipal("root", "ADMIN", List.of("ADMIN", "CONFIG_CHECKER")), on));
        assertFalse(TaskAccess.isBarredByFourEyes(ALICE, on));
        assertFalse(TaskAccess.isBarredByFourEyes(new AuthPrincipal("root", "SERVICE", List.of()), on), "a backend service is exempt");
        assertFalse(TaskAccess.isBarredByFourEyes(null, on));
        assertFalse(TaskAccess.isBarredByFourEyes(ROOT, null));
        // canAct alone still lets the super admin through; the rule is applied on top by WorkflowService
        assertTrue(TaskAccess.canAct(ROOT, null, List.of("alice"), List.of()));
    }

    @Test
    void theRuleNeedsTheFlagAndAMaker() {
        assertFalse(TaskAccess.isBarredByFourEyes(ROOT, java.util.Map.of("fourEyes", false, "makerId", "root")));
        assertFalse(TaskAccess.isBarredByFourEyes(ROOT, java.util.Map.of("makerId", "root")));
        assertFalse(TaskAccess.isBarredByFourEyes(ROOT, java.util.Map.of("fourEyes", true)));
        assertFalse(TaskAccess.isBarredByFourEyes(ROOT, java.util.Map.of("fourEyes", true, "makerId", " ")));
        assertTrue(TaskAccess.isBarredByFourEyes(ROOT, java.util.Map.of("fourEyes", "TRUE", "makerId", " root ")));
    }
}
