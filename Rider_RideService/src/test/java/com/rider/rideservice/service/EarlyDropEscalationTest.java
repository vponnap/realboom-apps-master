package com.rider.rideservice.service;


import com.rider.rideservice.shared.Money;
import com.railcab.resilient.DownstreamUnavailableException;
import com.rider.rideservice.client.CustomerPhoneClient;
import com.rider.rideservice.client.dto.NotificationRequest;
import com.rider.rideservice.client.dto.PricingEstimateResponse;
import com.rider.rideservice.entity.RideRequestEntity;
import com.rider.rideservice.model.DisputeReason;
import com.rider.rideservice.model.DisputeStatus;
import com.rider.rideservice.model.EarlyDropTimeoutAction;
import com.rider.rideservice.model.RideStatus;
import com.rider.rideservice.shared.exception.RideErrorCodes;
import com.rider.rideservice.shared.exception.RideRuleException;
import com.rider.rideservice.trip.TripConstants;
import com.rider.rideservice.websocket.RideEventMessage;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.transaction.PlatformTransactionManager;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static com.rider.rideservice.service.TripTestFixture.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Early-drop escalation (docs/RIDE_FLOW_FIXES_2026-11.md B6/F3): SMS to the customer's phone, ESCALATE on timeout,
 * the IVR answers 1 (accept) and 2 (dispute), and the dispute being opened at most once.
 */
class EarlyDropEscalationTest {

    private static final String PHONE = "+919876543210";

    private TripTestFixture f;
    private CustomerPhoneClient phones;
    private EarlyDropService service;

    @BeforeEach
    void setUp() {
        f = new TripTestFixture();
        phones = mock(CustomerPhoneClient.class);
        when(phones.findCustomerPhone(CUSTOMER_ID)).thenReturn(Optional.of(PHONE));
        service = new EarlyDropService(f.rideService, f.repo, f.stateMachine, f.lock, f.logger, f.publisher, f.nms,
                f.settings, f.positionResolver, f.clock, mock(PlatformTransactionManager.class), f.fareResolver,
                phones, f.disputes);
    }

    private RideRequestEntity requested() {
        f.ride(RideStatus.RIDE_STARTED);
        return service.request(RIDE_ID, DRIVER, null);
    }

    private List<NotificationRequest> notifications() {
        ArgumentCaptor<NotificationRequest> sent = ArgumentCaptor.forClass(NotificationRequest.class);
        verify(f.nms, atLeastOnce()).notify(sent.capture());
        return sent.getAllValues();
    }

    private NotificationRequest notification(String event) {
        return notifications().stream().filter(n -> event.equals(n.getEvent())).findFirst().orElseThrow();
    }

    @Test
    void theRequestGoesByPushInAppAndSmsToTheCustomersPhone_withTheContractVariables() {
        f.earlyDropRules(180, EarlyDropTimeoutAction.ESCALATE);

        requested();

        NotificationRequest push = notification(TripConstants.NMS_EARLY_DROP_REQUESTED);
        assertThat(push.getChannels()).containsExactly("FCM_PUSH", "IN_APP", "SMS");
        assertThat(push.getToPhone()).isEqualTo(PHONE);
        assertThat(push.getVariables()).containsEntry("rideId", RIDE_ID).containsEntry("finalFare", "180.00")
                .containsEntry("earlyDropExpiresAt", NOW.plusSeconds(180).toString());
        assertThat(push.getEntityType()).isEqualTo("RIDE");
    }

    @Test
    void withoutACustomerPhoneTheRequestStillGoesOutWithoutAnSmsRecipient() {
        when(phones.findCustomerPhone(CUSTOMER_ID)).thenReturn(Optional.empty());

        RideRequestEntity out = requested();

        assertThat(out.getStatus()).isEqualTo(RideStatus.EARLY_DROP_REQUESTED);
        assertThat(notification(TripConstants.NMS_EARLY_DROP_REQUESTED).getToPhone()).isNull();
    }

    @Test
    void escalateOnTimeout_completesAtTheEstimateWithAnOpenDispute_andTellsTheCustomer() {
        f.earlyDropRules(60, EarlyDropTimeoutAction.ESCALATE);
        requested();
        when(f.repo.findEarlyDropsDue(any(), anyInt())).thenReturn(List.of(f.current()));

        assertThat(service.applyTimeouts()).isEqualTo(1);

        RideRequestEntity ride = f.current();
        assertThat(ride.getStatus()).isEqualTo(RideStatus.PAYMENT_PENDING);
        assertThat(ride.getFinalFare()).isEqualByComparingTo("180.00");
        assertThat(ride.getDisputeStatus()).isEqualTo(DisputeStatus.OPEN);
        assertThat(ride.getDisputeReason()).isEqualTo(DisputeReason.EARLY_DROP_TIMEOUT);
        assertThat(ride.getDisputeOpenedAt()).isEqualTo(NOW);
        verify(f.publisher).publish(RideEventMessage.builder().event("RIDE_DISPUTE_OPENED").rideId(RIDE_ID)
                .status("RIDE_COMPLETED").finalFare(Money.of(new BigDecimal("180.00"), "INR")).disputeStatus("OPEN")
                .reason("EARLY_DROP_TIMEOUT").build());
        verify(f.logger).log(eq(RIDE_ID), eq("early_drop_escalated"), eq(RideStatus.EARLY_DROP_REQUESTED),
                eq(RideStatus.RIDE_COMPLETED), eq("SYSTEM"), eq("SYSTEM"), any(), eq(DRIVER_ID));
        NotificationRequest opened = notification("RIDE_DISPUTE_OPENED");
        assertThat(opened.getUserIds()).containsExactly(CUSTOMER_ID);
        assertThat(opened.getVariables()).containsEntry("reason", "EARLY_DROP_TIMEOUT").containsEntry("rideId", RIDE_ID);
        assertThat(opened.getChannels()).containsExactly("FCM_PUSH", "IN_APP");
        assertThat(notifications()).anySatisfy(n -> {
            assertThat(n.getEvent()).isEqualTo(TripConstants.NMS_EARLY_DROP_ACCEPTED);
            assertThat(n.getUserIds()).containsExactly(DRIVER_ID);
        });
    }

    @Test
    void escalateWithoutAnyFareWaitsForTheNextRun() {
        f.earlyDropRules(60, EarlyDropTimeoutAction.ESCALATE);
        requested();
        f.current().setEstimatedFare(null);
        when(f.pricing.estimate(any())).thenThrow(new DownstreamUnavailableException("pricing",
                DownstreamUnavailableException.Reason.FAILED, null));
        when(f.repo.findEarlyDropsDue(any(), anyInt())).thenReturn(List.of(f.current()));

        assertThat(service.applyTimeouts()).isZero();
        assertThat(f.current().getStatus()).isEqualTo(RideStatus.EARLY_DROP_REQUESTED);
        assertThat(f.current().getDisputeStatus()).isNull();
    }

    @Test
    void digitOneOnTheCallAcceptsAsTheCustomer() {
        requested();

        RideRequestEntity out = service.acceptByCall(RIDE_ID);

        assertThat(out.getStatus()).isEqualTo(RideStatus.PAYMENT_PENDING);
        assertThat(out.getDisputeStatus()).isNull();
        verify(f.logger).log(eq(RIDE_ID), eq(TripConstants.EVENT_EARLY_DROP_ACCEPTED), eq(RideStatus.EARLY_DROP_REQUESTED),
                eq(RideStatus.RIDE_COMPLETED), eq(CUSTOMER_ID), eq("USER"), any(), eq(DRIVER_ID));
    }

    @Test
    void digitTwoOpensADisputeByCall_andASecondAnswerIsRefused() {
        requested();

        RideRequestEntity out = service.escalate(RIDE_ID, DisputeReason.EARLY_DROP_DISPUTED_BY_CALL, "SYSTEM", "SYSTEM");
        assertThat(out.getDisputeReason()).isEqualTo(DisputeReason.EARLY_DROP_DISPUTED_BY_CALL);

        Throwable again = catchThrowable(() -> service.acceptByCall(RIDE_ID));
        assertThat(again).isInstanceOf(RideRuleException.class);
        assertThat(((RideRuleException) again).getErrorCode()).isEqualTo(RideErrorCodes.RIDE_INVALID_STATE);
        Throwable escalateAgain = catchThrowable(() ->
                service.escalate(RIDE_ID, DisputeReason.EARLY_DROP_TIMEOUT, "SYSTEM", "SYSTEM"));
        assertThat(escalateAgain).isInstanceOf(RideRuleException.class);
        assertThat(f.current().getDisputeReason()).isEqualTo(DisputeReason.EARLY_DROP_DISPUTED_BY_CALL);
    }

    @Test
    void anEscalatedRideWithoutAnEstimateIsChargedTheRequotedFare() {
        requested();
        f.current().setEstimatedFare(null);
        when(f.pricing.estimate(any())).thenReturn(PricingEstimateResponse.ofFare("CAB_ECONOMY", 3.3, 0.0,
                new BigDecimal("150"), null, null, 1.0, null, null));

        RideRequestEntity out = service.escalate(RIDE_ID, DisputeReason.EARLY_DROP_DISPUTED_BY_CALL, "SYSTEM", "SYSTEM");

        assertThat(out.getFinalFare()).isEqualByComparingTo("150.00");
        assertThat(out.getEstimatedFare()).isEqualByComparingTo("150.00");
    }

    @Test
    void aDeclineClearsTheCallMarkerSoANewRequestGetsItsOwnCall() {
        requested();
        f.current().setEarlyDropVoiceCallAt(NOW);

        service.decline(RIDE_ID, CUSTOMER);

        assertThat(f.current().getEarlyDropVoiceCallAt()).isNull();
    }
}
