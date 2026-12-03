package com.rider.rideservice.config;

import com.rider.rideservice.entity.RideRequestEntity;
import com.rider.rideservice.repository.RideRequestRepository;
import com.rider.rideservice.security.AuthPrincipal;
import com.rider.rideservice.security.JwtService;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class WebSocketAuthorizationConfigTest {

    private final RideRequestRepository rides = mock(RideRequestRepository.class);
    private final WebSocketAuthorizationConfig config = new WebSocketAuthorizationConfig(mock(JwtService.class), rides);

    @Test
    void driverMaySubscribeToOwnOffers() {
        assertThatCode(() -> config.authorizeSubscription("/topic/drivers/d1/offers", new AuthPrincipal("d1", "DRIVER")))
                .doesNotThrowAnyException();
    }

    @Test
    void driverCannotSubscribeToAnotherDriversOffers() {
        assertThatThrownBy(() -> config.authorizeSubscription("/topic/drivers/d2/offers", new AuthPrincipal("d1", "DRIVER")))
                .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void customerWithMatchingIdCannotSubscribeToDriverOffers() {
        assertThatThrownBy(() -> config.authorizeSubscription("/topic/drivers/d1/offers", new AuthPrincipal("d1", "CUSTOMER")))
                .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void malformedDriverDestinationsAreRejected() {
        var driver = new AuthPrincipal("d1", "DRIVER");
        for (String dest : new String[]{"/topic/drivers/d1", "/topic/drivers/d1/offers/x", "/topic/drivers//offers",
                "/topic/drivers/d1/other", "/topic/drivers/d1/offers/", null}) {
            assertThatThrownBy(() -> config.authorizeSubscription(dest, driver))
                    .as(String.valueOf(dest)).isInstanceOf(AccessDeniedException.class);
        }
    }

    @Test
    void rideTopicStillRequiresParticipation() {
        RideRequestEntity ride = RideRequestEntity.builder().id("r1").customerId("c1").driverId("d1").build();
        when(rides.findById("r1")).thenReturn(Optional.of(ride));
        when(rides.findById("nope")).thenReturn(Optional.empty());
        assertThatCode(() -> config.authorizeSubscription("/topic/rides/r1/chat", new AuthPrincipal("c1", "CUSTOMER")))
                .doesNotThrowAnyException();
        assertThatThrownBy(() -> config.authorizeSubscription("/topic/rides/r1", new AuthPrincipal("x", "CUSTOMER")))
                .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> config.authorizeSubscription("/topic/rides/nope", new AuthPrincipal("c1", "CUSTOMER")))
                .isInstanceOf(AccessDeniedException.class);
    }
}
