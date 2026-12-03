package com.rider.rideservice.events;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.rider.rideservice.service.EarlyDropVoiceAnswerService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/**
 * Consumes {@code nms-voice-responses} (the customer's answer to the early-drop confirmation call) and hands each
 * message to {@link EarlyDropVoiceAnswerService}, which is idempotent on {@code eventId}. A body that is not JSON is
 * logged and dropped (redelivering it cannot help); a processing failure is rethrown so the shared error handler retries
 * it and finally parks it on the dead-letter topic.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class VoiceResponseConsumer {

    private final ObjectMapper mapper;
    private final EarlyDropVoiceAnswerService answers;

    @KafkaListener(topics = VoiceResponseConstants.TOPIC, groupId = "${rider.kafka.voice-response-group:ride-voice-responses}")
    public void consume(String payload) {
        VoiceResponseEvent event;
        try {
            event = VoiceResponseEvent.from(mapper.readTree(payload));
        } catch (JsonProcessingException | IllegalArgumentException e) {
            log.warn("Unreadable nms-voice-responses message dropped: {}", e.getMessage());
            return;
        }
        answers.handle(event);
    }
}
