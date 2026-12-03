package com.rider.rideservice.service;


import com.rider.rideservice.shared.Money;
import com.railcab.resilient.DownstreamUnavailableException;
import com.rider.rideservice.client.PricingServiceClient;
import com.rider.rideservice.client.dto.LongPickupFeeRequest;
import com.rider.rideservice.client.dto.LongPickupFeeResponse;
import com.rider.rideservice.dto.AssignDriverRequest;
import com.rider.rideservice.entity.RideRequestEntity;
import com.rider.rideservice.model.RideStatus;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.reactive.function.client.WebClientResponseException;

import java.math.BigDecimal;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class RideAssignmentServiceTest {

    private static final String RIDE_ID = "ride-1";

    private RideService rideService;
    private PricingServiceClient pricing;
    private RideAssignmentService service;
    private RideRequestEntity ride;

    @BeforeEach
    void setUp() {
        rideService = mock(RideService.class);
        pricing = mock(PricingServiceClient.class);
        service = new RideAssignmentService(rideService, pricing);
        ride = RideRequestEntity.builder().id(RIDE_ID).status(RideStatus.SEARCHING).cityCode("HYD")
                .vehicleType("CAB_ECONOMY").estimatedFare(new BigDecimal("200.00")).build();
        when(rideService.getRide(RIDE_ID)).thenReturn(ride);
        when(rideService.assignDriver(anyString(), anyString(), any())).thenReturn(ride);
    }

    private static LongPickupFeeResponse fee(String amount) {
        return new LongPickupFeeResponse(new Money("INR", new BigDecimal(amount)), new BigDecimal("3"), new BigDecimal("10"),
                new Money("INR", new BigDecimal("50")));
    }

    @Test
    void withDistance_asksPricingWithTheRideCityAndVehicle_andPassesTheFee() {
        when(pricing.longPickupFee(any())).thenReturn(fee("40.00"));

        service.assign(RIDE_ID, new AssignDriverRequest("drv-1", 7.0));

        verify(pricing).longPickupFee(new LongPickupFeeRequest("HYD", "CAB_ECONOMY", 7.0));
        verify(rideService).assignDriver(RIDE_ID, "drv-1", new BigDecimal("40.00"));
    }

    @Test
    void withoutDistance_doesNotAskPricing() {
        service.assign(RIDE_ID, new AssignDriverRequest("drv-1", null));

        verify(pricing, never()).longPickupFee(any());
        verify(rideService).assignDriver(RIDE_ID, "drv-1", null);
    }

    @Test
    void repeatForTheDriverAlreadyAssigned_asksNothingAndChangesNothing() {
        ride.setDriverId("drv-1");
        ride.setStatus(RideStatus.DRIVER_ASSIGNED);

        RideRequestEntity result = service.assign(RIDE_ID, new AssignDriverRequest("drv-1", 7.0));

        assertThat(result).isSameAs(ride);
        verify(pricing, never()).longPickupFee(any());
        verify(rideService, never()).assignDriver(anyString(), anyString(), any());
    }

    @Test
    void repeatAfterTheDriverAccepted_isAlsoANoOp() {
        ride.setDriverId("drv-1");
        ride.setStatus(RideStatus.DRIVER_ACCEPTED);

        service.assign(RIDE_ID, new AssignDriverRequest("drv-1", 7.0));

        verify(rideService, never()).assignDriver(anyString(), anyString(), any());
    }

    @Test
    void pricingOutage_assignsWithoutAFee() {
        when(pricing.longPickupFee(any())).thenThrow(new DownstreamUnavailableException("pricing-service",
                DownstreamUnavailableException.Reason.TIMEOUT, null));

        service.assign(RIDE_ID, new AssignDriverRequest("drv-1", 7.0));

        verify(rideService).assignDriver(RIDE_ID, "drv-1", null);
    }

    @Test
    void pricingErrorAnswer_assignsWithoutAFee() {
        when(pricing.longPickupFee(any())).thenThrow(WebClientResponseException.create(
                HttpStatus.NOT_FOUND.value(), "Not Found", HttpHeaders.EMPTY, new byte[0], null));

        service.assign(RIDE_ID, new AssignDriverRequest("drv-1", 7.0));

        verify(rideService).assignDriver(RIDE_ID, "drv-1", null);
    }

    @Test
    void emptyPricingAnswer_assignsWithoutAFee() {
        ride.setVehicleType(null);
        when(pricing.longPickupFee(any())).thenReturn(null);

        service.assign(RIDE_ID, new AssignDriverRequest("drv-1", 7.0));

        verify(pricing).longPickupFee(new LongPickupFeeRequest("HYD", null, 7.0));
        verify(rideService).assignDriver(RIDE_ID, "drv-1", null);
    }

    @Test
    void thePricingCallIsNotMadeInsideATransaction() {
        AtomicBoolean txDuringHttp = new AtomicBoolean(false);
        when(pricing.longPickupFee(any())).thenAnswer(i -> {
            if (TransactionSynchronizationManager.isActualTransactionActive()) txDuringHttp.set(true);
            return fee("10.00");
        });

        service.assign(RIDE_ID, new AssignDriverRequest("drv-1", 5.0));

        assertThat(txDuringHttp).isFalse();
    }
}
