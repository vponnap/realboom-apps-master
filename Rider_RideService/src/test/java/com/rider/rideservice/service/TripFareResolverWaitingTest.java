package com.rider.rideservice.service;

import com.rider.rideservice.client.LocationServiceClient;
import com.rider.rideservice.client.PricingServiceClient;
import com.rider.rideservice.client.dto.PricingEstimateResponse;
import com.rider.rideservice.entity.RideRequestEntity;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/** The waiting charge reaches the fare even when the ride had no estimate to fold it into at start. */
class TripFareResolverWaitingTest {

    private final PricingServiceClient pricing = mock(PricingServiceClient.class);
    private final LocationServiceClient location = mock(LocationServiceClient.class);
    private final TripFareResolver resolver = new TripFareResolver(pricing, location);

    private static RideRequestEntity ride(BigDecimal estimate, BigDecimal waitingCharge) {
        RideRequestEntity ride = RideRequestEntity.builder().id("r1").customerId("c1").vehicleType("CAR")
                .pickupLat(12.9).pickupLng(77.6).dropLat(13.0).dropLng(77.7).distanceKm(8.0)
                .estimatedFare(estimate).build();
        ride.setWaitingCharge(waitingCharge);
        return ride;
    }

    private void quote(String fare) {
        PricingEstimateResponse estimate = mock(PricingEstimateResponse.class);
        when(estimate.estimatedFare()).thenReturn(new BigDecimal(fare));
        when(pricing.estimate(any())).thenReturn(estimate);
    }

    @Test
    void aReQuotedFareIncludesTheWaitingChargeFixedAtStart() {
        quote("200.00");

        assertThat(resolver.chargeableFare(ride(null, new BigDecimal("12.00")))).isEqualByComparingTo("212.00");
    }

    @Test
    void aReQuotedFareWithoutWaitingIsTheQuote() {
        quote("200.00");

        assertThat(resolver.chargeableFare(ride(null, null))).isEqualByComparingTo("200.00");
        assertThat(resolver.chargeableFare(ride(null, BigDecimal.ZERO))).isEqualByComparingTo("200.00");
    }

    @Test
    void aRideWithAnEstimateAlreadyHoldsTheChargeAndIsNotReQuoted() {
        // WaitingCharges.apply folded the charge into the estimate at start; nothing is added twice.
        assertThat(resolver.chargeableFare(ride(new BigDecimal("212.00"), new BigDecimal("12.00"))))
                .isEqualByComparingTo("212.00");
        verifyNoInteractions(pricing);
    }
}
