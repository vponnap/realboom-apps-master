package com.rider.rideservice.controller;

import com.rider.rideservice.security.AuthPrincipal;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** GET /rides/active: a user answers for itself (no IDOR), only the service token names the customer. */
class ActiveRideCustomerResolverTest {

    @Test
    void aCustomerAlwaysGetsTheirOwnIdWhateverTheParameterSays() {
        AuthPrincipal customer = new AuthPrincipal("cust-1", "CUSTOMER", "org-a");
        assertThat(ActiveRideCustomerResolver.customerId(customer, "cust-2")).isEqualTo("cust-1");
        assertThat(ActiveRideCustomerResolver.customerId(customer, null)).isEqualTo("cust-1");
    }

    @Test
    void anyOtherUserAlsoAnswersOnlyForItself() {
        assertThat(ActiveRideCustomerResolver.customerId(new AuthPrincipal("drv-1", "DRIVER"), "cust-2"))
                .isEqualTo("drv-1");
    }

    @Test
    void theServiceIdentityNamesTheCustomer() {
        AuthPrincipal service = new AuthPrincipal("internal-service", "SERVICE");
        assertThat(ActiveRideCustomerResolver.customerId(service, " cust-9 ")).isEqualTo("cust-9");
        assertThatThrownBy(() -> ActiveRideCustomerResolver.customerId(service, " "))
                .isInstanceOf(ResponseStatusException.class).hasMessageContaining("customerId");
    }

    @Test
    void aUserWhoseRoleIsNamedServiceStillAnswersOnlyForItself() {
        AuthPrincipal admin = new AuthPrincipal("admin-7", "SERVICE", "org-a");
        assertThat(ActiveRideCustomerResolver.customerId(admin, "cust-2")).isEqualTo("admin-7");
    }

    @Test
    void noCallerIsUnauthorized() {
        assertThatThrownBy(() -> ActiveRideCustomerResolver.customerId(null, "cust-1"))
                .isInstanceOf(ResponseStatusException.class).hasMessageContaining("401");
    }
}
