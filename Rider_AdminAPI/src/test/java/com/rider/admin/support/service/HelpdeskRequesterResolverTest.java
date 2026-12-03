package com.rider.admin.support.service;

import com.rider.admin.shared.exception.riderException;
import com.rider.admin.shared.security.AuthContext;
import com.rider.admin.support.model.RequesterType;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Requester type from the role claims; everyone else is refused. */
class HelpdeskRequesterResolverTest {

    private static AuthContext auth(String tenant, String... roles) {
        return new AuthContext("u1", roles.length == 0 ? null : roles[0], tenant, List.of(roles), "Asha K");
    }

    @Test
    void customerRoleMakesACustomerRequester() {
        HelpdeskRequester r = HelpdeskRequesterResolver.resolve(auth("org-a", "CUSTOMER"));
        assertThat(r.type()).isEqualTo(RequesterType.CUSTOMER);
        assertThat(r.userId()).isEqualTo("u1");
        assertThat(r.tenantId()).isEqualTo("org-a");
        assertThat(r.name()).isEqualTo("Asha K");
    }

    @Test
    void driverRoleWinsOverCustomerAndRoleNamesAreNormalized() {
        assertThat(HelpdeskRequesterResolver.resolve(auth("org-a", "customer", "ROLE_DRIVER")).type())
                .isEqualTo(RequesterType.DRIVER);
        assertThat(HelpdeskRequesterResolver.resolve(auth("org-a", " Driver ")).type()).isEqualTo(RequesterType.DRIVER);
    }

    @Test
    void singleRoleClaimIsUsedWhenTheListIsEmpty() {
        AuthContext legacy = new AuthContext("u1", "CUSTOMER", "org-a", List.of(), null);
        assertThat(HelpdeskRequesterResolver.resolve(legacy).type()).isEqualTo(RequesterType.CUSTOMER);
        AuthContext nullRoles = new AuthContext("u1", "DRIVER", "org-a", null, null);
        assertThat(HelpdeskRequesterResolver.resolve(nullRoles).type()).isEqualTo(RequesterType.DRIVER);
    }

    @Test
    void staffVendorsServicesAndRolelessCallersAre403() {
        assertRefused(auth("org-a", "SUPER_ADMIN"));
        assertRefused(auth("org-a", "SUPPORT", "VENDOR"));
        assertRefused(new AuthContext("svc", "SERVICE"));
        assertRefused(new AuthContext("u1", null, "org-a", List.of(), null));
        AuthContext withNullEntry = new AuthContext("u1", null, "org-a", java.util.Arrays.asList((String) null), null);
        assertRefused(withNullEntry);
    }

    @Test
    void missingCallerUserOrOrganizationIs403() {
        assertRefused(null);
        assertRefused(new AuthContext(" ", "CUSTOMER", "org-a", List.of("CUSTOMER"), null));
        assertRefused(auth(null, "CUSTOMER"));
        assertRefused(auth(" ", "DRIVER"));
    }

    private static void assertRefused(AuthContext auth) {
        assertThatThrownBy(() -> HelpdeskRequesterResolver.resolve(auth))
                .isInstanceOfSatisfying(riderException.class, e -> {
                    assertThat(e.getHttpStatus()).isEqualTo(HttpStatus.FORBIDDEN);
                    assertThat(e.getErrorCode()).isEqualTo("HELPDESK_REQUESTER_NOT_ALLOWED");
                });
    }
}
