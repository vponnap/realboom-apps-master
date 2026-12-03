package com.rider.rideservice.admin.trend;


import com.rider.rideservice.shared.Money;
import com.rider.rideservice.security.AuthPrincipal;
import com.rider.rideservice.security.SecurityConstants;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** The controller hands the caller's organization scope, taken from the token and never from the request, to the trend service. */
class InternalAdminRideTrendControllerTest {

    private final RideTrendService service = mock(RideTrendService.class);
    private final InternalAdminRideTrendController controller = new InternalAdminRideTrendController(service);

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    private static void signIn(AuthPrincipal principal) {
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(principal, null, List.of()));
    }

    @Test
    void anOrganizationCallerIsLimitedToItsOwnOrganization() {
        List<RideTrendPoint> points = List.of(new RideTrendPoint("2026-11-05", 1, 1, 0, new Money("INR", BigDecimal.TEN)));
        when(service.trend(eq(7), anyBoolean(), any())).thenReturn(points);
        signIn(new AuthPrincipal("u1", SecurityConstants.SERVICE_ROLE, "org-a"));

        assertThat(controller.trend(7)).isSameAs(points);

        verify(service).trend(7, false, "org-a");
    }

    @Test
    void aServiceCallerWithoutAnOrganizationIsNotLimited() {
        signIn(new AuthPrincipal("svc", SecurityConstants.SERVICE_ROLE));

        controller.trend(null);

        verify(service).trend(null, true, null);
    }

    @Test
    void aUserWithoutAnOrganizationSeesOnlyUnownedRides() {
        signIn(new AuthPrincipal("u2", "ADMIN"));

        controller.trend(30);

        verify(service).trend(30, false, null);
    }

    @Test
    void aFailureInTheServiceIsNotSwallowed() {
        when(service.trend(any(), anyBoolean(), any())).thenThrow(new IllegalStateException("db down"));

        assertThatThrownBy(() -> controller.trend(30)).isInstanceOf(IllegalStateException.class);
    }
}
