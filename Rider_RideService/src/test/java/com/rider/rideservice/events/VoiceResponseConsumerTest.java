package com.rider.rideservice.events;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.rider.rideservice.service.EarlyDropVoiceAnswerService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** nms-voice-responses: parsed (unknown fields ignored), unreadable bodies dropped, failures rethrown for retry. */
class VoiceResponseConsumerTest {

    private final EarlyDropVoiceAnswerService answers = mock(EarlyDropVoiceAnswerService.class);
    private final VoiceResponseConsumer consumer = new VoiceResponseConsumer(new ObjectMapper(), answers);

    @Test
    void aMessageIsParsedAndHandedOn() {
        consumer.consume("""
                {"eventId":"CA1_DIGITS-2","entityType":"RIDE","entityId":"r1","eventCode":"EARLY_DROP_CONFIRM_CALL",
                 "digit":"2","outcome":"ANSWERED","occurredAt":"2026-11-08T10:00:00Z","tenantId":"org-a","extra":1}
                """);

        ArgumentCaptor<VoiceResponseEvent> event = ArgumentCaptor.forClass(VoiceResponseEvent.class);
        verify(answers).handle(event.capture());
        assertThat(event.getValue()).isEqualTo(new VoiceResponseEvent("CA1_DIGITS-2", "RIDE", "r1",
                "EARLY_DROP_CONFIRM_CALL", "2", "ANSWERED", "2026-11-08T10:00:00Z", "org-a"));
        assertThat(event.getValue().isRideEarlyDropAnswer()).isTrue();
        assertThat(event.getValue().hasDigit()).isTrue();
    }

    @Test
    void nullAndBlankFieldsBecomeNull() {
        consumer.consume("{\"eventId\":\"e\",\"entityType\":\"RIDE\",\"entityId\":\"r1\",\"digit\":null,\"outcome\":\" \"}");

        ArgumentCaptor<VoiceResponseEvent> event = ArgumentCaptor.forClass(VoiceResponseEvent.class);
        verify(answers).handle(event.capture());
        assertThat(event.getValue().digit()).isNull();
        assertThat(event.getValue().outcome()).isNull();
        assertThat(event.getValue().hasDigit()).isFalse();
        assertThat(event.getValue().isRideEarlyDropAnswer()).as("no event code").isFalse();
    }

    @Test
    void anUnreadableBodyIsDropped() {
        consumer.consume("not json {");
        verify(answers, never()).handle(any());
    }

    @Test
    void aProcessingFailureIsRethrownForTheErrorHandler() {
        doThrow(new IllegalStateException("db down")).when(answers).handle(any());

        assertThatThrownBy(() -> consumer.consume("{\"eventId\":\"e\"}")).isInstanceOf(IllegalStateException.class);
    }
}
