package com.railcab.wallet.adapter.out.persistence.jdbc;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.railcab.wallet.adapter.out.persistence.JdbcValues;
import com.railcab.wallet.adapter.out.persistence.PersistenceSql;
import com.railcab.wallet.domain.model.OutboxEvent;
import com.railcab.wallet.domain.model.OutboxStatus;
import com.railcab.wallet.domain.port.OutboxRepository;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** PostgreSQL adapter of {@link OutboxRepository} ({@code wallet_outbox}, payload as JSONB). */
@Component
public class OutboxJdbcAdapter implements OutboxRepository {

    private static final TypeReference<Map<String, Object>> MAP = new TypeReference<>() {
    };

    private final JdbcTemplate jdbc;
    private final ObjectMapper json;

    public OutboxJdbcAdapter(JdbcTemplate jdbc, ObjectMapper json) {
        this.jdbc = jdbc;
        this.json = json;
    }

    @Override
    public void append(OutboxEvent event) {
        jdbc.update(PersistenceSql.OUTBOX_INSERT, event.id(), event.eventType(), event.aggregateId(),
                event.messageKey(), write(event.payload()), JdbcValues.ts(event.createdAt()));
    }

    @Override
    public List<Pending> fetchPending(int limit) {
        return jdbc.query(PersistenceSql.OUTBOX_PENDING, (rs, n) -> new Pending(new OutboxEvent(
                JdbcValues.uuid(rs, "id"), rs.getString("event_type"), rs.getString("aggregate_id"),
                rs.getString("message_key"), read(rs.getString("payload")), JdbcValues.instant(rs, "created_at")),
                rs.getInt("attempts")), limit);
    }

    @Override
    public void markSent(UUID id, Instant sentAt) {
        jdbc.update(PersistenceSql.OUTBOX_SENT, JdbcValues.ts(sentAt), id);
    }

    @Override
    public void markFailed(UUID id, int attempts, String error, boolean giveUp) {
        jdbc.update(PersistenceSql.OUTBOX_FAILED, (giveUp ? OutboxStatus.FAILED : OutboxStatus.PENDING).name(),
                attempts, error, id);
    }

    private String write(Map<String, Object> payload) {
        try {
            return json.writeValueAsString(payload);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Outbox payload is not serialisable", e);
        }
    }

    private Map<String, Object> read(String payload) {
        try {
            return json.readValue(payload, MAP);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Outbox payload is not readable", e);
        }
    }
}
