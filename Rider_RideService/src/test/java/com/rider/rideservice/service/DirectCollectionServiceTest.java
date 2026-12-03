package com.rider.rideservice.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.railcab.resilient.DownstreamUnavailableException;
import com.rider.rideservice.client.DispatchServiceClient;
import com.rider.rideservice.client.dto.DriverSummary;
import com.rider.rideservice.entity.RideRequestEntity;
import com.rider.rideservice.model.CashCollectionChannel;
import com.rider.rideservice.model.RideStatus;
import com.rider.rideservice.security.AuthPrincipal;
import com.rider.rideservice.shared.exception.RideConflictException;
import java.math.BigDecimal;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class DirectCollectionServiceTest {

    private static final AuthPrincipal DRIVER = new AuthPrincipal("drv-1", "DRIVER");
    private static final AuthPrincipal CUSTOMER = new AuthPrincipal("c1", "CUSTOMER");
    private static final DriverSummary SUMMARY = new DriverSummary("drv-1", "Ravi", "+91900", "AUTO", "TS1", "Bajaj", null, null);

    private RideService rides;
    private RideSplitService splits;
    private DispatchServiceClient dispatch;
    private DirectCollectionService service;

    @BeforeEach
    void setUp() {
        rides = mock(RideService.class);
        splits = mock(RideSplitService.class);
        dispatch = mock(DispatchServiceClient.class);
        service = new DirectCollectionService(rides, splits, dispatch);
    }

    private static RideRequestEntity ride(RideStatus status, String method) {
        return RideRequestEntity.builder().id("r1").customerId("c1").driverId("drv-1").tenantId("org-a")
                .status(status).paymentMethod(method).build();
    }

    @Test
    void confirmingFixesTheSplitRightAway() {
        RideRequestEntity closed = ride(RideStatus.CLOSED, "UPI");
        when(rides.confirmCash("r1", DRIVER, CashCollectionChannel.UPI)).thenReturn(closed);

        assertThat(service.confirm("r1", DRIVER, CashCollectionChannel.UPI)).isSameAs(closed);
        verify(splits).splitOf(closed);
    }

    @Test
    void aRideWithASplitIsNotSplitAgain() {
        RideRequestEntity closed = ride(RideStatus.CLOSED, "Cash");
        closed.setDriverShare(new BigDecimal("90.00"));
        when(rides.confirmCash("r1", DRIVER, CashCollectionChannel.CASH)).thenReturn(closed);

        service.confirm("r1", DRIVER, CashCollectionChannel.CASH);
        verifyNoInteractions(splits);
    }

    @Test
    void aSplitThatCannotBeFixedNeverFailsTheConfirmation() {
        RideRequestEntity closed = ride(RideStatus.CLOSED, "UPI");
        when(rides.confirmCash(any(), any(), any())).thenReturn(closed);
        when(splits.splitOf(closed)).thenThrow(new DownstreamUnavailableException("franchise-service",
                DownstreamUnavailableException.Reason.FAILED, null)).thenThrow(new IllegalStateException("no plan"));

        assertThat(service.confirm("r1", DRIVER, CashCollectionChannel.UPI)).isSameAs(closed);
        assertThat(service.confirm("r1", DRIVER, CashCollectionChannel.UPI)).isSameAs(closed);
        verify(splits, org.mockito.Mockito.times(2)).splitOf(closed);
    }

    @Test
    void aRefusedConfirmationFixesNothing() {
        when(rides.confirmCash(any(), any(), any())).thenThrow(new RideConflictException("not direct"));

        assertThatThrownBy(() -> service.confirm("r1", DRIVER, CashCollectionChannel.CASH)).isInstanceOf(RideConflictException.class);
        verifyNoInteractions(splits);
    }

    @Test
    void theRidesCustomerSeesTheDriversUpiIdWhilePaymentIsPending() {
        when(dispatch.getDriverUpiId("drv-1", "org-a")).thenReturn(Optional.of("ravi@okbank"));

        assertThat(service.forCaller(ride(RideStatus.PAYMENT_PENDING, "UPI"), SUMMARY, CUSTOMER).upiId()).isEqualTo("ravi@okbank");
        assertThat(service.forCaller(ride(RideStatus.PAYMENT_PENDING, "Cash"), SUMMARY, CUSTOMER).upiId()).isEqualTo("ravi@okbank");
    }

    @Test
    void nobodyElseAndNoOtherMomentSeesIt() {
        assertThat(service.forCaller(ride(RideStatus.PAYMENT_PENDING, "UPI"), SUMMARY, new AuthPrincipal("c2", "CUSTOMER")))
                .isSameAs(SUMMARY);
        assertThat(service.forCaller(ride(RideStatus.PAYMENT_PENDING, "UPI"), SUMMARY, DRIVER)).isSameAs(SUMMARY);
        assertThat(service.forCaller(ride(RideStatus.PAYMENT_PENDING, "UPI"), SUMMARY, null)).isSameAs(SUMMARY);
        assertThat(service.forCaller(ride(RideStatus.RIDE_STARTED, "UPI"), SUMMARY, CUSTOMER)).isSameAs(SUMMARY);
        assertThat(service.forCaller(ride(RideStatus.CLOSED, "UPI"), SUMMARY, CUSTOMER)).isSameAs(SUMMARY);
        assertThat(service.forCaller(ride(RideStatus.PAYMENT_PENDING, "Card"), SUMMARY, CUSTOMER)).isSameAs(SUMMARY);
        assertThat(service.forCaller(ride(RideStatus.PAYMENT_PENDING, "Wallet"), SUMMARY, CUSTOMER)).isSameAs(SUMMARY);
        assertThat(service.forCaller(ride(RideStatus.PAYMENT_PENDING, "UPI"), null, CUSTOMER)).isNull();
        RideRequestEntity noDriver = ride(RideStatus.PAYMENT_PENDING, "UPI");
        noDriver.setDriverId(null);
        assertThat(service.forCaller(noDriver, SUMMARY, CUSTOMER)).isSameAs(SUMMARY);
        verify(dispatch, never()).getDriverUpiId(any(), any());
    }

    @Test
    void aDriverWithoutUpiIdOrADispatchOutageLeavesTheSummaryAsItIs() {
        when(dispatch.getDriverUpiId("drv-1", "org-a")).thenReturn(Optional.empty());
        assertThat(service.forCaller(ride(RideStatus.PAYMENT_PENDING, "UPI"), SUMMARY, CUSTOMER)).isSameAs(SUMMARY);

        when(dispatch.getDriverUpiId("drv-1", "org-a")).thenThrow(new DownstreamUnavailableException("dispatch-service",
                DownstreamUnavailableException.Reason.FAILED, null));
        assertThat(service.forCaller(ride(RideStatus.PAYMENT_PENDING, "UPI"), SUMMARY, CUSTOMER)).isSameAs(SUMMARY);
    }
}
