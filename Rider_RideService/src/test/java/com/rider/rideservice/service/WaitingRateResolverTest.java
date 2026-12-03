package com.rider.rideservice.service;

import com.railcab.resilient.DownstreamUnavailableException;
import com.rider.rideservice.client.PricingServiceClient;
import com.rider.rideservice.client.dto.WaitingRateResponse;
import com.rider.rideservice.entity.RideRequestEntity;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** The waiting rate from Pricing, degrading to 0 so the driver's arrival is never blocked. */
class WaitingRateResolverTest {

    private final PricingServiceClient pricing = mock(PricingServiceClient.class);
    private final WaitingRateResolver resolver = new WaitingRateResolver(pricing);
    private final RideRequestEntity ride = RideRequestEntity.builder().id("r1").cityCode("BLR").vehicleType("AUTO").build();

    @Test
    void theCardsRateIsUsedAtScaleFour() {
        when(pricing.waitingRate("BLR", "AUTO")).thenReturn(new WaitingRateResponse(new BigDecimal("1.5"), "BLR", "AUTO"));
        assertThat(resolver.rateFor(ride)).isEqualTo(new BigDecimal("1.5000"));
    }

    @Test
    void pricingDownMeansNoWaitingCharge() {
        when(pricing.waitingRate("BLR", "AUTO")).thenThrow(new DownstreamUnavailableException("pricing",
                DownstreamUnavailableException.Reason.FAILED, null));
        assertThat(resolver.rateFor(ride)).isEqualByComparingTo("0");
    }

    @Test
    void anEmptyAnswerOrARefusalMeansNoWaitingCharge() {
        when(pricing.waitingRate("BLR", "AUTO")).thenReturn(null);
        assertThat(resolver.rateFor(ride)).isEqualByComparingTo("0");

        when(pricing.waitingRate("BLR", "AUTO")).thenReturn(new WaitingRateResponse(null, null, "AUTO"));
        assertThat(resolver.rateFor(ride)).isEqualByComparingTo("0");

        when(pricing.waitingRate("BLR", "AUTO")).thenThrow(new IllegalArgumentException("400 unknown vehicle type"));
        assertThat(resolver.rateFor(ride)).isEqualByComparingTo("0");
    }
}
