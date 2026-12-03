package com.rider.rideservice.service;

import com.rider.rideservice.client.DispatchServiceClient;
import com.rider.rideservice.client.LocationServiceClient;
import com.rider.rideservice.client.NmsServiceClient;
import com.rider.rideservice.client.PricingServiceClient;
import com.rider.rideservice.config.RideServiceProperties;
import com.rider.rideservice.config.RideSettings;
import com.rider.rideservice.entity.RideRequestEntity;
import com.rider.rideservice.events.EventBusPublisher;
import com.rider.rideservice.model.CashCollectionChannel;
import com.rider.rideservice.model.PaymentStatus;
import com.rider.rideservice.model.RideStatus;
import com.rider.rideservice.repository.RideRequestRepository;
import com.rider.rideservice.repository.TripHistoryRepository;
import com.rider.rideservice.security.AuthPrincipal;
import com.rider.rideservice.shared.exception.RideConflictException;
import com.rider.rideservice.statemachine.RideStateMachine;
import com.rider.rideservice.websocket.RideEventMessage;
import com.rider.rideservice.websocket.RideEventPublisher;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.access.AccessDeniedException;

import java.math.BigDecimal;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class RideServiceConfirmCashTest {

    private static final String RIDE_ID = "ride-1";
    private static final AuthPrincipal DRIVER = new AuthPrincipal("drv-1", "DRIVER");

    private RideRequestRepository repo;
    private RideEventPublisher events;
    private RideLifecycleLogger lifecycle;
    private RideService service;

    @BeforeEach
    void setUp() {
        repo = mock(RideRequestRepository.class);
        events = mock(RideEventPublisher.class);
        RideLockService lock = mock(RideLockService.class);
        when(lock.withLock(eq(RIDE_ID), any()))
                .thenAnswer(i -> ((java.util.function.Supplier<?>) i.getArgument(1)).get());
        when(repo.save(any(RideRequestEntity.class))).thenAnswer(i -> i.getArgument(0));
        service = new RideService(repo, mock(TripHistoryRepository.class), new RideStateMachine(),
                lifecycle = mock(RideLifecycleLogger.class), lock, events, mock(PricingServiceClient.class),
                mock(DispatchServiceClient.class), mock(LocationServiceClient.class), mock(NmsServiceClient.class),
                new RideSettings(new RideServiceProperties(null, null, null, null, new RideServiceProperties.StartOtp(5, 10))),
                mock(EventBusPublisher.class));
    }

    private RideRequestEntity ride(RideStatus status, String method) {
        RideRequestEntity r = RideRequestEntity.builder().id(RIDE_ID).customerId("c1").driverId("drv-1")
                .status(status).paymentMethod(method).estimatedFare(new BigDecimal("120.00")).build();
        r.setPaymentStatus(PaymentStatus.PENDING);
        when(repo.findById(RIDE_ID)).thenReturn(Optional.of(r));
        return r;
    }

    @Test
    void assignedDriverConfirmsCash_closesRideAndMarksPaid() {
        ride(RideStatus.PAYMENT_PENDING, "cash");
        RideRequestEntity result = service.confirmCash(RIDE_ID, DRIVER);
        assertThat(result.getStatus()).isEqualTo(RideStatus.CLOSED);
        assertThat(result.getPaymentStatus()).isEqualTo(PaymentStatus.COMPLETED);
        assertThat(result.getPaymentId()).isEqualTo("CASH-" + RIDE_ID);
        assertThat(result.getFinalFare()).isEqualByComparingTo("120.00");
        org.mockito.InOrder order = org.mockito.Mockito.inOrder(events);
        order.verify(events).publish(com.rider.rideservice.websocket.RideEventMessage.builder().event("PAYMENT_COMPLETED")
                .rideId(RIDE_ID).status("PAYMENT_COMPLETED").paymentStatus("COMPLETED")
                .finalFare(com.rider.rideservice.shared.Money.of(new java.math.BigDecimal("120.00"), "INR")).paymentMethod("CASH")
                .collectedVia("CASH").build());
        order.verify(events).publish(com.rider.rideservice.websocket.RideEventMessage.builder().event("RIDE_CLOSED")
                .rideId(RIDE_ID).status("CLOSED").paymentStatus("COMPLETED")
                .finalFare(com.rider.rideservice.shared.Money.of(new java.math.BigDecimal("120.00"), "INR")).paymentMethod("CASH").build());
    }

    @Test
    void upiCollectionIsRecordedInTheLifecycleMetadataAndTheCompletedFrame() {
        ride(RideStatus.PAYMENT_PENDING, "Cash");

        RideRequestEntity result = service.confirmCash(RIDE_ID, DRIVER, CashCollectionChannel.UPI);

        assertThat(result.getStatus()).isEqualTo(RideStatus.CLOSED);
        assertThat(result.getPaymentId()).isEqualTo("CASH-" + RIDE_ID);
        verify(lifecycle).log(eq(RIDE_ID), eq("payment_completed"), eq(RideStatus.PAYMENT_PENDING),
                eq(RideStatus.PAYMENT_COMPLETED), eq("CASH-" + RIDE_ID), eq("SYSTEM"),
                eq(Map.of("paymentStatus", "COMPLETED", "collectedVia", "UPI")), eq("drv-1"));
        ArgumentCaptor<RideEventMessage> frames = ArgumentCaptor.forClass(RideEventMessage.class);
        verify(events, atLeastOnce()).publish(frames.capture());
        assertThat(frames.getAllValues()).filteredOn(f -> "PAYMENT_COMPLETED".equals(f.getEvent()))
                .singleElement().extracting(RideEventMessage::getCollectedVia).isEqualTo("UPI");
        assertThat(frames.getAllValues()).filteredOn(f -> "RIDE_CLOSED".equals(f.getEvent()))
                .singleElement().extracting(RideEventMessage::getCollectedVia).isNull();
    }

    @Test
    void aNullChannelAndTheTwoArgumentFormRecordCash() {
        ride(RideStatus.PAYMENT_PENDING, "Cash");

        service.confirmCash(RIDE_ID, DRIVER, null);

        verify(lifecycle).log(eq(RIDE_ID), eq("payment_completed"), any(), any(), any(), any(),
                eq(Map.of("paymentStatus", "COMPLETED", "collectedVia", "CASH")), any());
    }

    @Test
    void anOnlinePaymentResultRecordsNoCollectionChannel() {
        RideRequestEntity r = ride(RideStatus.PAYMENT_PENDING, "UPI");

        service.applyPaymentResult(RIDE_ID, new com.rider.rideservice.dto.PaymentResultRequest("COMPLETED", "pay-9", null));

        assertThat(r.getStatus()).isEqualTo(RideStatus.CLOSED);
        verify(lifecycle).log(eq(RIDE_ID), eq("payment_completed"), any(), any(), any(), any(),
                eq(Map.of("paymentStatus", "COMPLETED")), any());
        ArgumentCaptor<RideEventMessage> frames = ArgumentCaptor.forClass(RideEventMessage.class);
        verify(events, atLeastOnce()).publish(frames.capture());
        assertThat(frames.getAllValues()).allSatisfy(f -> assertThat(f.getCollectedVia()).isNull());
    }

    @Test
    void upiCannotBeConfirmedWhileTheFareIsUnderDispute() {
        RideRequestEntity disputed = ride(RideStatus.PAYMENT_PENDING, "Cash");
        disputed.setDisputeStatus(com.rider.rideservice.model.DisputeStatus.OPEN);

        assertThatThrownBy(() -> service.confirmCash(RIDE_ID, DRIVER, CashCollectionChannel.UPI))
                .isInstanceOf(RideConflictException.class).hasMessageContaining("under review");
        verify(repo, never()).save(any());
    }

    @Test
    void cashCannotBeConfirmedWhileTheFareIsUnderDispute() {
        RideRequestEntity disputed = ride(RideStatus.PAYMENT_PENDING, "Cash");
        disputed.setDisputeStatus(com.rider.rideservice.model.DisputeStatus.OPEN);

        assertThatThrownBy(() -> service.confirmCash(RIDE_ID, DRIVER))
                .isInstanceOf(com.rider.rideservice.shared.exception.RideConflictException.class)
                .hasMessageContaining("under review");
        verify(repo, never()).save(any());
    }

    @Test
    void cashCanBeConfirmedOnceTheDisputeIsResolved() {
        RideRequestEntity resolved = ride(RideStatus.PAYMENT_PENDING, "Cash");
        resolved.setDisputeStatus(com.rider.rideservice.model.DisputeStatus.RESOLVED_ACCEPTED);

        assertThat(service.confirmCash(RIDE_ID, DRIVER).getStatus()).isEqualTo(RideStatus.CLOSED);
    }

    @Test
    void rideCompletedIsAdvancedThenPaid() {
        ride(RideStatus.RIDE_COMPLETED, "Cash");
        assertThat(service.confirmCash(RIDE_ID, DRIVER).getStatus()).isEqualTo(RideStatus.CLOSED);
    }

    @Test
    void otherDriverOrCustomerIsForbidden() {
        ride(RideStatus.PAYMENT_PENDING, "Cash");
        assertThatThrownBy(() -> service.confirmCash(RIDE_ID, new AuthPrincipal("drv-2", "DRIVER")))
                .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> service.confirmCash(RIDE_ID, new AuthPrincipal("drv-1", "CUSTOMER")))
                .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> service.confirmCash(RIDE_ID, null)).isInstanceOf(AccessDeniedException.class);
        verify(repo, never()).save(any());
    }

    @Test
    void cardAndWalletRidesAreAConflict() {
        for (String method : new String[] {"Card", "Wallet", "RAZORPAY"}) {
            ride(RideStatus.PAYMENT_PENDING, method);
            assertThatThrownBy(() -> service.confirmCash(RIDE_ID, DRIVER, CashCollectionChannel.UPI))
                    .isInstanceOf(RideConflictException.class).hasMessageContaining("directly");
        }
        verify(repo, never()).save(any());
    }

    @Test
    void aUpiRideIsADirectCollection_theChannelIsStoredOnTheRide() {
        RideRequestEntity r = ride(RideStatus.PAYMENT_PENDING, "UPI");

        RideRequestEntity result = service.confirmCash(RIDE_ID, DRIVER, CashCollectionChannel.UPI);

        assertThat(result.getStatus()).isEqualTo(RideStatus.CLOSED);
        assertThat(result.getPaymentStatus()).isEqualTo(PaymentStatus.COMPLETED);
        assertThat(r.getCollectionChannel()).isEqualTo("UPI");
    }

    @Test
    void aCashRideConfirmedByAnOlderAppStoresTheCashChannel() {
        RideRequestEntity r = ride(RideStatus.PAYMENT_PENDING, "Cash");

        service.confirmCash(RIDE_ID, DRIVER);

        assertThat(r.getCollectionChannel()).isEqualTo("CASH");
    }

    @Test
    void anOnlinePaymentStoresNoChannel() {
        RideRequestEntity r = ride(RideStatus.PAYMENT_PENDING, "UPI");

        service.applyPaymentResult(RIDE_ID, new com.rider.rideservice.dto.PaymentResultRequest("COMPLETED", "pay-1", null));

        assertThat(r.getCollectionChannel()).isNull();
    }

    @Test
    void wrongStateIsConflict() {
        ride(RideStatus.RIDE_STARTED, "Cash");
        assertThatThrownBy(() -> service.confirmCash(RIDE_ID, DRIVER)).isInstanceOf(RideConflictException.class);
        verify(repo, never()).save(any());
    }

    @Test
    void repeatOnAlreadyPaidRideReturnsRideUnchanged() {
        RideRequestEntity r = ride(RideStatus.CLOSED, "Cash");
        r.setPaymentStatus(PaymentStatus.COMPLETED);
        assertThat(service.confirmCash(RIDE_ID, DRIVER)).isSameAs(r);
        verify(repo, never()).save(any());
    }

    @Test
    void aRideWithNoFareAtAll_isRefused409FareUnavailable_andNothingIsPaid() {
        RideRequestEntity r = ride(RideStatus.PAYMENT_PENDING, "Cash");
        r.setEstimatedFare(null);
        r.setFinalFare(null);

        Throwable t = org.assertj.core.api.Assertions.catchThrowable(
                () -> service.confirmCash(RIDE_ID, new AuthPrincipal("drv-1", "DRIVER")));

        assertThat(t).isInstanceOf(com.rider.rideservice.shared.exception.RideRuleException.class);
        assertThat(((com.rider.rideservice.shared.exception.RideRuleException) t).getErrorCode())
                .isEqualTo(com.rider.rideservice.shared.exception.RideErrorCodes.RIDE_FARE_UNAVAILABLE);
        assertThat(r.getPaymentStatus()).isEqualTo(PaymentStatus.PENDING);
        assertThat(r.getStatus()).isEqualTo(RideStatus.PAYMENT_PENDING);
        verify(repo, never()).save(any());
    }

    @Test
    void aCompletedRideWithNoFare_isNotEvenAdvanced() {
        RideRequestEntity r = ride(RideStatus.RIDE_COMPLETED, "Cash");
        r.setEstimatedFare(null);

        assertThatThrownBy(() -> service.confirmCash(RIDE_ID, new AuthPrincipal("drv-1", "DRIVER")))
                .isInstanceOf(com.rider.rideservice.shared.exception.RideRuleException.class);
        assertThat(r.getStatus()).isEqualTo(RideStatus.RIDE_COMPLETED);
    }
}
