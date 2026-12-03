package com.rider.admin.ride.controller;


import com.rider.admin.shared.money.Money;
import com.rider.admin.ride.dto.BookingRideView;
import com.rider.admin.ride.service.RideService;
import com.rider.admin.shared.exception.riderException;
import com.rider.admin.shared.security.AuthContext;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import java.math.BigDecimal;
import java.time.Clock;
import java.util.HashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/** Fare amounts in the ride action bodies reach the service as exact decimals (10.1 stays 10.1, never a double). */
class RideControllerAmountsTest {

    private final RideService rides = mock(RideService.class);
    private final RideController controller = new RideController(rides, Clock.systemUTC());
    private final AuthContext admin = new AuthContext("admin-1", "ADMIN");

    @Test
    void overrideFarePassesTheFareAsADecimal() {
        when(rides.overrideFare(any(), any(), any(), any())).thenReturn(BookingRideView.builder().build());

        controller.overrideFare("r1", Map.of("fare", 10.1d, "reason", "goodwill"), admin);
        controller.overrideFare("r2", Map.of("fare", "250.50", "reason", "goodwill"), admin);

        verify(rides).overrideFare(eq("r1"), eq(Money.of(new BigDecimal("10.1"), "INR")), eq("goodwill"), eq(admin));
        verify(rides).overrideFare(eq("r2"), eq(Money.of(new BigDecimal("250.50"), "INR")), eq("goodwill"), eq(admin));
    }

    @Test
    void overrideFareWithoutAFareIsABadRequest() {
        assertThatThrownBy(() -> controller.overrideFare("r1", Map.of("reason", "x"), admin))
                .isInstanceOfSatisfying(riderException.class, e -> org.assertj.core.api.Assertions.assertThat(e.getHttpStatus())
                        .isEqualTo(HttpStatus.BAD_REQUEST));
        verifyNoInteractions(rides);
    }

    @Test
    void forceCompleteTakesAnOptionalNumericOverrideFare() {
        when(rides.forceComplete(any(), any(), any(), any())).thenReturn(BookingRideView.builder().build());
        Map<String, Object> withFare = new HashMap<>(Map.of("reason", "stuck", "overrideFare", 75));
        Map<String, Object> withoutFare = new HashMap<>(Map.of("reason", "stuck", "overrideFare", "75"));

        controller.forceComplete("r1", withFare, admin);
        controller.forceComplete("r2", withoutFare, admin);

        verify(rides).forceComplete(eq("r1"), eq("stuck"), eq(Money.of(new BigDecimal("75"), "INR")), eq(admin));
        verify(rides).forceComplete(eq("r2"), eq("stuck"), isNull(), eq(admin));
    }
}
