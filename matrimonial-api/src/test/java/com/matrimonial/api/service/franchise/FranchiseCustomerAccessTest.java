package com.matrimonial.api.service.franchise;

import com.matrimonial.api.domain.Profile;
import com.matrimonial.api.domain.User;
import com.matrimonial.api.exception.CustomerNotFoundException;
import com.matrimonial.api.repository.ProfileRepository;
import com.matrimonial.api.repository.UserRepository;
import com.matrimonial.api.service.identity.OrganizationVisibility;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** Organization A's customers are invisible to organization B, and a franchise person only reaches their own franchises. */
class FranchiseCustomerAccessTest {
    private ProfileRepository profiles;
    private UserRepository users;
    private OrganizationVisibility visibility;
    private FranchiseCustomerAccess access;

    @BeforeEach
    void setUp() {
        profiles = mock(ProfileRepository.class);
        users = mock(UserRepository.class);
        visibility = mock(OrganizationVisibility.class);
        access = new FranchiseCustomerAccess(profiles, users, visibility, org.mockito.Mockito.mock(com.matrimonial.api.service.engagement.CustomerAgentDirectory.class), new com.matrimonial.api.config.FranchiseMatrimonyProperties());
        when(visibility.callerFranchises()).thenReturn(List.of());
    }

    private void customer(String profileId, String userId, String tenant, String franchise) {
        when(profiles.findById(profileId)).thenReturn(Optional.of(Profile.builder().id(profileId).userId(userId).build()));
        when(users.findById(userId)).thenReturn(Optional.of(User.builder().id(userId).tenantId(tenant).franchiseId(franchise).build()));
    }

    @Test
    void returnsACustomerOfTheCallersOrganization() {
        customer("p1", "u1", "org-a", "fr-1");

        FranchiseCustomerAccess.Customer found = access.require("org-a", "p1");

        assertThat(found.profile().getId()).isEqualTo("p1");
        assertThat(found.user().getFranchiseId()).isEqualTo("fr-1");
    }

    @Test
    void aCustomerOfAnotherOrganizationLooksLikeOneThatDoesNotExist() {
        customer("p1", "u1", "org-a", "fr-1");

        assertThatThrownBy(() -> access.require("org-b", "p1")).isInstanceOf(CustomerNotFoundException.class);
    }

    @Test
    void anUnknownProfileOrAccountIsNotFound() {
        when(profiles.findById("nope")).thenReturn(Optional.empty());
        when(profiles.findById("orphan")).thenReturn(Optional.of(Profile.builder().id("orphan").userId("gone").build()));
        when(users.findById("gone")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> access.require("org-a", "nope")).isInstanceOf(CustomerNotFoundException.class);
        assertThatThrownBy(() -> access.require("org-a", "orphan")).isInstanceOf(CustomerNotFoundException.class);
    }

    @Test
    void aFranchisePersonOnlyReachesTheirOwnFranchises() {
        customer("mine", "u1", "org-a", "fr-1");
        customer("other", "u2", "org-a", "fr-2");
        customer("none", "u3", "org-a", null);
        when(visibility.callerFranchises()).thenReturn(List.of("fr-1"));

        assertThat(access.require("org-a", "mine").profile().getId()).isEqualTo("mine");
        assertThatThrownBy(() -> access.require("org-a", "other")).isInstanceOf(CustomerNotFoundException.class);
        assertThatThrownBy(() -> access.require("org-a", "none")).isInstanceOf(CustomerNotFoundException.class);
    }

    @Test
    void aPersonInNoFranchiseReachesEveryFranchiseOfTheOrganization() {
        customer("p1", "u1", "org-a", "fr-1");
        customer("p2", "u2", "org-a", "fr-2");

        assertThat(access.require("org-a", "p1")).isNotNull();
        assertThat(access.require("org-a", "p2")).isNotNull();
        assertThat(access.allowsFranchise("fr-9")).isTrue();
    }

    @Test
    void blankTenantsCountAsNoOrganization() {
        customer("p1", "u1", "", "fr-1");

        assertThat(access.require(null, "p1")).isNotNull();
    }

    @Test
    void exposesTheCallersFranchises() {
        when(visibility.callerFranchises()).thenReturn(List.of("fr-1", "fr-2"));

        assertThat(access.callerFranchises()).containsExactly("fr-1", "fr-2");
        assertThat(access.allowsFranchise("fr-2")).isTrue();
        assertThat(access.allowsFranchise("fr-3")).isFalse();
        assertThat(access.allowsFranchise(null)).isFalse();
    }
}
