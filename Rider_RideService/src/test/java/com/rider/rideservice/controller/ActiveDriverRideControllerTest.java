package com.rider.rideservice.controller;

import com.rider.rideservice.activeride.ActiveRideLookupService;
import com.rider.rideservice.dto.RideResponse;
import com.rider.rideservice.entity.RideRequestEntity;
import com.rider.rideservice.model.RideStatus;
import com.rider.rideservice.security.AuthPrincipal;
import com.rider.rideservice.shared.dto.ResponseObject;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ActiveDriverRideControllerTest {

    private final ActiveRideLookupService lookup = mock(ActiveRideLookupService.class);
    private final ActiveDriverRideController controller = new ActiveDriverRideController(lookup);

    @Test
    void returnsTheDriversActiveRide() {
        RideRequestEntity ride = RideRequestEntity.builder().id("r1").driverId("d1").customerId("c1")
                .status(RideStatus.DRIVER_ASSIGNED).build();
        when(lookup.findActiveRide("d1")).thenReturn(Optional.of(ride));

        ResponseObject response = controller.active(new AuthPrincipal("d1", "DRIVER"));

        assertThat(response.getObject()).isInstanceOf(RideResponse.class);
        assertThat(((RideResponse) response.getObject()).id()).isEqualTo("r1");
    }

    @Test
    void noActiveRideIsANullObject() {
        when(lookup.findActiveRide("d1")).thenReturn(Optional.empty());

        assertThat(controller.active(new AuthPrincipal("d1", "DRIVER")).getObject()).isNull();
    }

    @Test
    void onlyDriversMayAsk() {
        assertThatThrownBy(() -> controller.active(null)).isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> controller.active(new AuthPrincipal("c1", "CUSTOMER")))
                .isInstanceOf(AccessDeniedException.class);
        verify(lookup, never()).findActiveRide(any());
    }
}
