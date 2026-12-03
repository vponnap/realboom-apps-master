package com.rider.driverearningsservice.security;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class TenantAccessTest {

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    private static void as(AuthPrincipal principal) {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, null, List.of()));
    }

    @Test
    void userWithOrganizationSeesOwnAndLegacyRecordsOnly() {
        as(new AuthPrincipal("u1", "DRIVER", "org-a"));
        assertThat(TenantAccess.canSee("org-a")).isTrue();
        assertThat(TenantAccess.canSee(null)).isTrue();
        assertThat(TenantAccess.canSee("")).isTrue();
        assertThat(TenantAccess.canSee("org-b")).isFalse();
        assertThat(TenantAccess.stamp()).isEqualTo("org-a");
        assertThat(TenantAccess.scope().unrestricted()).isFalse();
    }

    @Test
    void userWithoutOrganizationSeesOnlyUnownedRecordsAndStoresNull() {
        as(new AuthPrincipal("u1", "DRIVER"));
        assertThat(TenantAccess.canSee(null)).isTrue();
        assertThat(TenantAccess.canSee("org-a")).isFalse();
        assertThat(TenantAccess.stamp()).isNull();
        assertThat(TenantAccess.scope().unrestricted()).isFalse();
    }

    @Test
    void serviceCallerWithoutOrganizationIsUnrestrictedAndStoresNull() {
        as(new AuthPrincipal("internal-service", AuthPrincipal.SERVICE_ROLE, null));
        assertThat(TenantAccess.canSee("org-a")).isTrue();
        assertThat(TenantAccess.canSee("org-b")).isTrue();
        assertThat(TenantAccess.stamp()).isNull();
    }

    @Test
    void serviceCallerActingForAnOrganizationIsLimitedToIt() {
        as(new AuthPrincipal("internal-service", AuthPrincipal.SERVICE_ROLE, "org-a"));
        assertThat(TenantAccess.canSee("org-a")).isTrue();
        assertThat(TenantAccess.canSee(null)).isTrue();
        assertThat(TenantAccess.canSee("org-b")).isFalse();
        assertThat(TenantAccess.stamp()).isEqualTo("org-a");
    }

    @Test
    void noCallerIsUnrestrictedAndStoresNull() {
        assertThat(TenantAccess.canSee("org-a")).isTrue();
        assertThat(TenantAccess.stamp()).isNull();
    }
}
