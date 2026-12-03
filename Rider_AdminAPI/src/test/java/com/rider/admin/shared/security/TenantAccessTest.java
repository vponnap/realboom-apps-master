package com.rider.admin.shared.security;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** Authenticated scope, especially users without an organization versus trusted service work. */
class TenantAccessTest {

    @AfterEach
    void clearSecurity() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void anOrganizationCannotReadUnownedOrOtherOrganizationsRecords() {
        String tenant = TenantAccess.tenantFilter(new AuthContext("a", "SUPPORT", "org-a", List.of("SUPPORT"), null));
        assertThat(TenantAccess.allows(tenant, "org-a")).isTrue();
        for (String owner : new String[]{null, "", "default", "org-b"}) {
            assertThat(TenantAccess.allows(tenant, owner)).isFalse();
        }
    }

    @Test
    void defaultSeesItsOwnAndLegacyRecordsButNoOtherOrganization() {
        assertThat(TenantAccess.allows("default", null)).isTrue();
        assertThat(TenantAccess.allows("default", "")).isTrue();
        assertThat(TenantAccess.allows("default", "default")).isTrue();
        assertThat(TenantAccess.allows("default", "org-a")).isFalse();
    }

    @Test
    void aSessionWithoutAnOrganizationIsLimitedToLegacyRecords() {
        String tenant = TenantAccess.tenantFilter(new AuthContext("a", "SUPPORT"));
        assertThat(tenant).isEmpty();
        assertThat(TenantAccess.allows(tenant, null)).isTrue();
        assertThat(TenantAccess.allows(tenant, "default")).isFalse();
        assertThat(TenantAccess.allows(tenant, "org-a")).isFalse();
    }

    @Test
    void onlyServicesWithoutAnOrganizationAndBackgroundWorkAreUnrestricted() {
        assertThat(TenantAccess.tenantFilter(new AuthContext("svc", "SERVICE"))).isNull();
        assertThat(TenantAccess.tenantFilter(null)).isNull();
        assertThat(TenantAccess.allows(null, "org-b")).isTrue();
        assertThat(TenantAccess.tenantFilter(new AuthContext("svc", "SERVICE", "org-a", List.of("SERVICE"), null)))
                .isEqualTo("org-a");
    }

    @Test
    void reportScopeComesFromTheAuthenticatedPrincipal() {
        AuthContext caller = new AuthContext("a", "SUPPORT", "org-a", List.of("SUPPORT"), null);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(caller, null, List.of()));
        assertThat(TenantAccess.currentTenantFilter()).isEqualTo("org-a");
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("unknown-principal", null, List.of()));
        assertThat(TenantAccess.currentTenantFilter()).isEmpty();
    }
}
