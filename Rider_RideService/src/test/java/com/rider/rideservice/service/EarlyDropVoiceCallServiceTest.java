package com.rider.rideservice.service;

import com.rider.rideservice.client.CustomerPhoneClient;
import com.rider.rideservice.client.dto.NotificationRequest;
import com.rider.rideservice.config.EarlyDropSettings;
import com.rider.rideservice.entity.RideRequestEntity;
import com.rider.rideservice.model.EarlyDropTimeoutAction;
import com.rider.rideservice.model.RideStatus;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.transaction.PlatformTransactionManager;

import java.util.List;
import java.util.Optional;

import static com.rider.rideservice.service.TripTestFixture.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** EARLY_DROP_CONFIRM_CALL: once, after the delay and before the answer time, by VOICE to the customer's phone. */
class EarlyDropVoiceCallServiceTest {

    private static final String PHONE = "+919876543210";

    private TripTestFixture f;
    private CustomerPhoneClient phones;
    private EarlyDropVoiceCallService service;

    @BeforeEach
    void setUp() {
        f = new TripTestFixture();
        phones = mock(CustomerPhoneClient.class);
        when(phones.findCustomerPhone(CUSTOMER_ID)).thenReturn(Optional.of(PHONE));
        service = new EarlyDropVoiceCallService(f.repo, f.settings, phones, f.nms, f.clock,
                mock(PlatformTransactionManager.class));
        doReturn(new EarlyDropSettings(180, EarlyDropTimeoutAction.ESCALATE, 45)).when(f.settings).earlyDrop(CITY, TENANT);
    }

    private RideRequestEntity pending(long requestedSecondsAgo, long expiresInSeconds) {
        RideRequestEntity ride = f.ride(RideStatus.EARLY_DROP_REQUESTED);
        ride.setEarlyDropRequestedAt(NOW.minusSeconds(requestedSecondsAgo));
        ride.setEarlyDropExpiresAt(NOW.plusSeconds(expiresInSeconds));
        when(f.repo.findEarlyDropsAwaitingCall(anyInt())).thenReturn(List.of(ride));
        return ride;
    }

    @Test
    void afterTheDelayTheCustomerIsCalledOnceWithTheContractVariables() {
        pending(45, 135);
        when(f.repo.claimEarlyDropVoiceCall(eq(RIDE_ID), eq(NOW))).thenReturn(1).thenReturn(0);

        assertThat(service.callDue()).isEqualTo(1);
        assertThat(service.callDue()).as("claimed: never called twice").isZero();

        ArgumentCaptor<NotificationRequest> call = ArgumentCaptor.forClass(NotificationRequest.class);
        verify(f.nms).notify(call.capture());
        assertThat(call.getValue().getEvent()).isEqualTo("EARLY_DROP_CONFIRM_CALL");
        assertThat(call.getValue().getChannels()).containsExactly("VOICE");
        assertThat(call.getValue().getToPhone()).isEqualTo(PHONE);
        assertThat(call.getValue().getEntityType()).isEqualTo("RIDE");
        assertThat(call.getValue().getEntityId()).isEqualTo(RIDE_ID);
        assertThat(call.getValue().getVariables()).containsEntry("rideId", RIDE_ID).containsEntry("finalFare", "180.00")
                .containsEntry("dropAddress", "Hebbal");
    }

    @Test
    void beforeTheDelayOrAfterTheAnswerTimeNothingHappens() {
        pending(44, 136);
        assertThat(service.callDue()).isZero();

        pending(200, 0);
        assertThat(service.callDue()).isZero();

        verify(f.repo, never()).claimEarlyDropVoiceCall(anyString(), any());
        verify(phones, never()).findCustomerPhone(anyString());
    }

    @Test
    void aCityWithTheCallOffIsNeverCalled() {
        doReturn(new EarlyDropSettings(180, EarlyDropTimeoutAction.ESCALATE, 0)).when(f.settings).earlyDrop(CITY, TENANT);
        pending(100, 80);

        assertThat(service.callDue()).isZero();
        verify(f.repo, never()).claimEarlyDropVoiceCall(anyString(), any());
    }

    @Test
    void withoutAPhoneTheCallIsMarkedSkippedAndNotRequested() {
        when(phones.findCustomerPhone(CUSTOMER_ID)).thenReturn(Optional.empty());
        pending(60, 100);
        when(f.repo.claimEarlyDropVoiceCall(eq(RIDE_ID), any())).thenReturn(1);

        assertThat(service.callDue()).isZero();
        verify(f.repo).claimEarlyDropVoiceCall(eq(RIDE_ID), any());
        verify(f.nms, never()).notify(any());
    }

    @Test
    void anNmsOutageIsLoggedAndTheSweepGoesOn() {
        pending(60, 100);
        when(f.repo.claimEarlyDropVoiceCall(eq(RIDE_ID), any())).thenReturn(1);
        org.mockito.Mockito.doThrow(new IllegalStateException("outbox down")).when(f.nms).notify(any());

        assertThat(service.callDue()).isZero();
    }

    @Test
    void isDueNeedsARequestTime() {
        assertThat(EarlyDropVoiceCallService.isDue(RideRequestEntity.builder().build(),
                new EarlyDropSettings(60, EarlyDropTimeoutAction.ACCEPT, 10), NOW)).isFalse();
        assertThat(EarlyDropVoiceCallService.isDue(RideRequestEntity.builder().earlyDropRequestedAt(NOW.minusSeconds(10))
                .build(), new EarlyDropSettings(60, EarlyDropTimeoutAction.ACCEPT, 10), NOW))
                .as("no answer time stored: still open").isTrue();
    }

    @Test
    void theSchedulerPlacesTheCalls() {
        EarlyDropService timeouts = mock(EarlyDropService.class);
        EarlyDropVoiceCallService calls = mock(EarlyDropVoiceCallService.class);
        new EarlyDropTimeoutScheduler(timeouts, calls).placeConfirmationCalls();
        verify(calls).callDue();
        verify(timeouts, never()).applyTimeouts();
    }
}
