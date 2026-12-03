package com.railcab.config.outbox;

import java.time.Clock;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Component;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.railcab.config.outbox.persistence.ConfigOutbox;
import com.railcab.config.outbox.repository.ConfigOutboxRepository;
import com.railcab.config.setting.model.ScopeType;

/** Writes change events into the outbox. Call it inside the transaction that applies the change. */
@Component
public class ConfigOutboxService {

    private final ConfigOutboxRepository outbox;
    private final ObjectMapper objectMapper;
    private final Clock clock;

    public ConfigOutboxService(ConfigOutboxRepository outbox, ObjectMapper objectMapper, Clock clock) {
        this.outbox = outbox;
        this.objectMapper = objectMapper;
        this.clock = clock;
    }

    /** Records "{@code keys} changed in this scope at {@code version}". */
    public void recordChange(long version, List<String> keys, ScopeType scopeType, String scopeId) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("version", version);
        payload.put("keys", keys);
        payload.put("scopeType", scopeType.name());
        payload.put("scopeId", scopeId);
        ConfigOutbox event = new ConfigOutbox();
        event.setEventType(OutboxConstants.EVENT_CONFIG_CHANGED);
        try {
            event.setPayload(objectMapper.writeValueAsString(payload));
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Cannot serialise change event", e);
        }
        event.setCreatedAt(clock.instant());
        outbox.save(event);
    }
}
