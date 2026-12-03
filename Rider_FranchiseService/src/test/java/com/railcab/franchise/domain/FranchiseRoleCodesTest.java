package com.railcab.franchise.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.railcab.franchise.domain.UamAccess.UamUser;

class FranchiseRoleCodesTest {

    private final FranchiseSettings settings = new FranchiseSettings("RBM", 5, "FRANCHISE_OWNER", "franchise_agent", "INR");

    @Test
    void scopedCodesAreUpperCaseBaseUnderscoreApplication() {
        assertThat(FranchiseRoleCodes.ownerRole(settings, "matrimony")).isEqualTo("FRANCHISE_OWNER_MATRIMONY");
        assertThat(FranchiseRoleCodes.agentRole(settings, " Ride ")).isEqualTo("FRANCHISE_AGENT_RIDE");
    }

    @Test
    void namesAndDescriptionsAreReadable() {
        assertThat(FranchiseRoleCodes.ownerName("Matrimony")).isEqualTo("Franchise owner - Matrimony");
        assertThat(FranchiseRoleCodes.agentName("Matrimony")).isEqualTo("Franchise agent - Matrimony");
        assertThat(FranchiseRoleCodes.ownerDescription("Matrimony")).contains("Matrimony").contains("adds its agents");
        assertThat(FranchiseRoleCodes.agentDescription("Matrimony")).isEqualTo("Works for a franchise in Matrimony.");
    }

    @Test
    void aRoleBelongsToABaseOnlyAsTheCodeItselfOrBaseUnderscoreSuffix() {
        assertThat(FranchiseRoleCodes.isRoleOf("FRANCHISE_OWNER", "FRANCHISE_OWNER")).isTrue();
        assertThat(FranchiseRoleCodes.isRoleOf("FRANCHISE_OWNER", "franchise_owner_matrimony")).isTrue();
        assertThat(FranchiseRoleCodes.isRoleOf("franchise_owner", " FRANCHISE_OWNER_RIDE ")).isTrue();
        assertThat(FranchiseRoleCodes.isRoleOf("FRANCHISE_OWNER", "FRANCHISE_OWNERSHIP_AUDITOR")).isFalse();
        assertThat(FranchiseRoleCodes.isRoleOf("FRANCHISE_OWNER", "FRANCHISE_OWNER_")).isFalse();
        assertThat(FranchiseRoleCodes.isRoleOf("FRANCHISE_OWNER", "FRANCHISE_AGENT_RIDE")).isFalse();
        assertThat(FranchiseRoleCodes.isRoleOf("FRANCHISE_OWNER", null)).isFalse();
        assertThat(FranchiseRoleCodes.isRoleOf(null, "X")).isFalse();
    }

    @Test
    void ownersAndAgentsAreRecognisedByGenericOrScopedRoles() {
        assertThat(FranchiseRoleCodes.isOwner(settings, new UamUser("u", "n", "e", List.of("CUSTOMER", "FRANCHISE_OWNER_RIDE")))).isTrue();
        assertThat(FranchiseRoleCodes.isOwner(settings, new UamUser("u", "n", "e", List.of("FRANCHISE_OWNER")))).isTrue();
        assertThat(FranchiseRoleCodes.isOwner(settings, new UamUser("u", "n", "e", List.of("FRANCHISE_AGENT_RIDE")))).isFalse();
        assertThat(FranchiseRoleCodes.isAgent(settings, new UamUser("u", "n", "e", List.of("FRANCHISE_AGENT")))).isTrue();
        assertThat(FranchiseRoleCodes.isAgent(settings, new UamUser("u", "n", "e", List.of("FRANCHISE_AGENT_MATRIMONY")))).isTrue();
        assertThat(FranchiseRoleCodes.isAgent(settings, new UamUser("u", "n", "e", null))).isFalse();
        assertThat(FranchiseRoleCodes.isAgent(settings, null)).isFalse();
    }
}
