package com.matrimonial.api.service.identity;

import com.matrimonial.api.domain.Profile;
import com.matrimonial.api.domain.User;
import com.matrimonial.api.repository.UserRepository;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** Members only meet members of their own organization. */
class OrganizationVisibilityTest {
    private final UserRepository users = mock(UserRepository.class);
    private final OrganizationVisibility visibility = new OrganizationVisibility(users, mock(com.matrimonial.api.repository.ProfileRepository.class));

    private void user(String id, String tenant) {
        when(users.findById(id)).thenReturn(Optional.of(User.builder().id(id).tenantId(tenant).build()));
    }

    @Test
    void sameOrganizationCanSeeEachOther() {
        user("a1", "org-a");
        user("a2", "org-a");
        assertThat(visibility.sameOrganization("a1", "a2")).isTrue();
        assertThat(visibility.canSee("a1", Profile.builder().userId("a2").build())).isTrue();
    }

    @Test
    void anotherOrganizationLooksLikeNobody() {
        user("a1", "org-a");
        user("b1", "org-b");
        assertThat(visibility.sameOrganization("a1", "b1")).isFalse();
        assertThat(visibility.canSee("a1", Profile.builder().userId("b1").build())).isFalse();
    }

    @Test
    void anAccountWithoutAnOrganizationOnlyMeetsOthersWithout() {
        user("n1", null);
        user("n2", " ");
        user("a1", "org-a");
        assertThat(visibility.sameOrganization("n1", "n2")).isTrue();
        assertThat(visibility.sameOrganization("n1", "a1")).isFalse();
    }

    private void signedInAs(String tenant, String... authorities) {
        signedInWithFranchises(tenant, java.util.List.of(), authorities);
    }

    private void signedInWithFranchises(String tenant, java.util.List<String> franchises, String... authorities) {
        var token = new org.springframework.security.authentication.UsernamePasswordAuthenticationToken("staff", null,
                java.util.Arrays.stream(authorities).map(org.springframework.security.core.authority.SimpleGrantedAuthority::new).toList());
        token.setDetails(new CallerSession(tenant, franchises));
        org.springframework.security.core.context.SecurityContextHolder.getContext().setAuthentication(token);
    }

    @org.junit.jupiter.api.AfterEach
    void clearSecurityContext() {
        org.springframework.security.core.context.SecurityContextHolder.clearContext();
    }

    @Test
    void staffOfOneOrganizationCannotReachAnotherOrganizationsMembers() {
        user("a1", "org-a");
        user("b1", "org-b");
        signedInAs("org-a", "ROLE_OPS");
        assertThat(visibility.callerCanSeeUser("a1")).isTrue();
        assertThat(visibility.callerCanSeeUser("b1")).isFalse();
        assertThat(visibility.callerCanSee(Profile.builder().userId("b1").build())).isFalse();
    }

    private void customer(String id, String tenant, String franchise) {
        when(users.findById(id)).thenReturn(Optional.of(User.builder().id(id).tenantId(tenant).franchiseId(franchise).build()));
    }

    @Test
    void aFranchisePersonSeesOnlyCustomersOfTheirOwnFranchises() {
        customer("own", "org-a", "fr-1");
        customer("second", "org-a", "fr-2");
        customer("other", "org-a", "fr-9");
        customer("none", "org-a", null);
        signedInWithFranchises("org-a", java.util.List.of("fr-1", "fr-2"), "ROLE_OPS");

        assertThat(visibility.callerCanSeeUser("own")).isTrue();
        assertThat(visibility.callerCanSeeUser("second")).isTrue();
        assertThat(visibility.callerCanSeeUser("other")).isFalse();
        assertThat(visibility.callerCanSeeUser("none")).isFalse();
        assertThat(visibility.callerCanSeeUser("missing")).isFalse();
        assertThat(visibility.callerCanSee(Profile.builder().userId("other").build())).isFalse();
        assertThat(visibility.callerCanSee(Profile.builder().userId("own").build())).isTrue();
    }

    @Test
    void theFranchiseRuleAlsoLimitsTheViewerBasedChecks() {
        customer("staff", "org-a", null);
        customer("own", "org-a", "fr-1");
        customer("other", "org-a", "fr-9");
        customer("none", "org-a", null);
        signedInWithFranchises("org-a", java.util.List.of("fr-1"), "ROLE_OPS");

        // the franchise person (user id "staff") is always allowed to reach their own record
        assertThat(visibility.canSee("staff", Profile.builder().userId("own").build())).isTrue();
        assertThat(visibility.canSee("staff", Profile.builder().userId("other").build())).isFalse();
        assertThat(visibility.canSee("staff", Profile.builder().userId("none").build())).isFalse();
        assertThat(visibility.canSee("staff", Profile.builder().userId("staff").build())).isTrue();
        assertThat(visibility.inTenant("org-a", Profile.builder().userId("own").build())).isTrue();
        assertThat(visibility.inTenant("org-a", Profile.builder().userId("other").build())).isFalse();
        assertThat(visibility.callerFranchiseAllows(null)).isFalse();
        assertThat(visibility.callerFranchises()).containsExactly("fr-1");
    }

    @Test
    void aCallerInNoFranchiseSeesWhatTheySawBefore() {
        customer("own", "org-a", "fr-1");
        customer("none", "org-a", null);
        signedInAs("org-a", "ROLE_OPS");

        assertThat(visibility.callerCanSeeUser("own")).isTrue();
        assertThat(visibility.callerCanSeeUser("none")).isTrue();
        assertThat(visibility.callerFranchiseAllows("own")).isTrue();
        assertThat(visibility.callerFranchises()).isEmpty();
    }

    @Test
    void aTrustedServiceAndCodeOutsideARequestAreNotLimitedByFranchise() {
        customer("none", "org-a", null);
        assertThat(visibility.callerFranchiseAllows("none")).isTrue();
        assertThat(visibility.callerFranchises()).isEmpty();
        signedInWithFranchises("org-a", java.util.List.of("fr-1"), "ROLE_SERVICE");
        assertThat(visibility.callerFranchiseAllows("none")).isTrue();
        assertThat(visibility.callerFranchises()).isEmpty();
    }

    @Test
    void aFranchisePersonStillCannotReachAnotherOrganization() {
        customer("b-own", "org-b", "fr-1");
        signedInWithFranchises("org-a", java.util.List.of("fr-1"), "ROLE_OPS");

        assertThat(visibility.callerCanSeeUser("b-own")).isFalse();
    }

    @Test
    void aTrustedServiceAndCodeOutsideARequestAreNotLimited() {
        user("b1", "org-b");
        assertThat(visibility.callerCanSeeUser("b1")).isTrue();
        signedInAs(null, "ROLE_SERVICE");
        assertThat(visibility.callerCanSeeUser("b1")).isTrue();
    }
}
