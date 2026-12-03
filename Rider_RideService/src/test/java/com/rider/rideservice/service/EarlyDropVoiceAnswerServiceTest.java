package com.rider.rideservice.service;

import com.rider.rideservice.entity.RideRequestEntity;
import com.rider.rideservice.events.VoiceResponseEvent;
import com.rider.rideservice.model.DisputeReason;
import com.rider.rideservice.repository.RideInboxRepository;
import com.rider.rideservice.repository.RideRequestRepository;
import com.rider.rideservice.shared.exception.NotFoundException;
import com.rider.rideservice.shared.exception.RideErrorCodes;
import com.rider.rideservice.shared.exception.RideRuleException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/** The IVR answer: 1 accepts, 2 disputes, status-only messages and replays change nothing, tenants must match. */
class EarlyDropVoiceAnswerServiceTest {

    private static final Instant NOW = Instant.parse("2026-11-08T10:00:00Z");

    private EarlyDropService earlyDrop;
    private RideInboxRepository inbox;
    private RideRequestRepository rides;
    private EarlyDropVoiceAnswerService service;

    @BeforeEach
    void setUp() {
        earlyDrop = mock(EarlyDropService.class);
        inbox = mock(RideInboxRepository.class);
        rides = mock(RideRequestRepository.class);
        service = new EarlyDropVoiceAnswerService(earlyDrop, inbox, rides, Clock.fixed(NOW, ZoneOffset.UTC));
        when(rides.findById("r1")).thenReturn(Optional.of(RideRequestEntity.builder().id("r1").tenantId("org-a").build()));
    }

    private static VoiceResponseEvent answer(String eventId, String digit, String tenant) {
        return new VoiceResponseEvent(eventId, "RIDE", "r1", "EARLY_DROP_CONFIRM_CALL", digit, "ANSWERED",
                NOW.toString(), tenant);
    }

    @Test
    void digitOneAcceptsAndIsRecorded() {
        assertThat(service.handle(answer("CA1_DIGITS-1", "1", "org-a"))).isTrue();

        verify(earlyDrop).acceptByCall("r1");
        verify(inbox).record("CA1_DIGITS-1", "nms-voice-responses", "r1", NOW);
    }

    @Test
    void digitTwoEscalatesToADisputeByCall() {
        assertThat(service.handle(answer("CA1_DIGITS-2", "2", "org-a"))).isTrue();

        verify(earlyDrop).escalate("r1", DisputeReason.EARLY_DROP_DISPUTED_BY_CALL, "SYSTEM", "SYSTEM");
        verify(inbox).record(eq("CA1_DIGITS-2"), anyString(), eq("r1"), any());
    }

    @Test
    void aReplayedEventIsSkipped() {
        when(inbox.contains("CA1_DIGITS-1")).thenReturn(true);

        assertThat(service.handle(answer("CA1_DIGITS-1", "1", "org-a"))).isFalse();
        verifyNoInteractions(earlyDrop);
        verify(inbox, never()).record(anyString(), anyString(), anyString(), any());
    }

    @Test
    void aStatusMessageWithoutADigitLeavesTheRideToTheTimeout() {
        VoiceResponseEvent noAnswer = new VoiceResponseEvent("CA1_NO_ANSWER", "RIDE", "r1", "EARLY_DROP_CONFIRM_CALL",
                null, "NO_ANSWER", NOW.toString(), null);

        assertThat(service.handle(noAnswer)).isFalse();
        verifyNoInteractions(earlyDrop);
        verifyNoInteractions(inbox);
    }

    @Test
    void anotherDigitIsRecordedWithoutADecision() {
        assertThat(service.handle(answer("CA1_DIGITS-9", "9", null))).isFalse();
        verifyNoInteractions(earlyDrop);
        verify(inbox).record(eq("CA1_DIGITS-9"), anyString(), eq("r1"), any());
    }

    @Test
    void anAnswerNamingNoOrganizationCannotDecideARideThatHasOne() {
        assertThat(service.handle(answer("CA1_DIGITS-1", "1", null))).isFalse();
        verifyNoInteractions(earlyDrop);
    }

    @Test
    void anotherOrganizationsAnswerIsIgnored() {
        assertThat(service.handle(answer("CA1_DIGITS-1", "1", "org-b"))).isFalse();
        verifyNoInteractions(earlyDrop);
        verify(inbox).record(eq("CA1_DIGITS-1"), anyString(), eq("r1"), any());
    }

    @Test
    void notARideEarlyDropAnswerIsIgnored() {
        VoiceResponseEvent other = new VoiceResponseEvent("e1", "BOOKING", "b1", "OTHER", "1", "ANSWERED", null, null);
        assertThat(service.handle(other)).isFalse();
        verifyNoInteractions(earlyDrop, inbox);
    }

    @Test
    void anAlreadyDecidedRequestIsRecordedAndNotDecidedAgain() {
        when(earlyDrop.acceptByCall("r1")).thenThrow(RideRuleException.invalidState("answered"));

        assertThat(service.handle(answer("CA1_DIGITS-1", "1", "org-a"))).isFalse();
        verify(inbox).record(eq("CA1_DIGITS-1"), anyString(), eq("r1"), any());
    }

    @Test
    void aMissingFareIsRethrownUnrecordedSoKafkaRedelivers() {
        when(earlyDrop.escalate(anyString(), any(), anyString(), anyString())).thenThrow(new RideRuleException(
                HttpStatus.CONFLICT, RideErrorCodes.RIDE_FARE_UNAVAILABLE, "no fare"));

        assertThatThrownBy(() -> service.handle(answer("CA1_DIGITS-2", "2", "org-a"))).isInstanceOf(RideRuleException.class);
        verify(inbox, never()).record(anyString(), anyString(), anyString(), any());
    }

    @Test
    void anUnknownRideIsRecordedAndIgnored() {
        when(rides.findById("r1")).thenReturn(Optional.empty());
        when(earlyDrop.acceptByCall("r1")).thenThrow(new NotFoundException("Ride not found: r1"));

        assertThat(service.handle(answer("CA1_DIGITS-1", "1", "org-a"))).isFalse();
        verify(inbox).record(eq("CA1_DIGITS-1"), anyString(), eq("r1"), any());
    }

    @Test
    void sameTenantNeedsTheRidesOwnOrganization() {
        assertThat(EarlyDropVoiceAnswerService.sameTenant(" org-a ", "org-a")).isTrue();
        assertThat(EarlyDropVoiceAnswerService.sameTenant("org-b", "org-a")).isFalse();
        // an answer naming no organization cannot answer for a ride that has one (a forged report)
        assertThat(EarlyDropVoiceAnswerService.sameTenant(null, "org-a")).isFalse();
        assertThat(EarlyDropVoiceAnswerService.sameTenant(" ", "org-a")).isFalse();
        // legacy rides of no organization: only an answer of no organization
        assertThat(EarlyDropVoiceAnswerService.sameTenant(null, null)).isTrue();
        assertThat(EarlyDropVoiceAnswerService.sameTenant("org-a", null)).isFalse();
    }
}
