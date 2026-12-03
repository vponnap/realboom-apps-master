package com.railcab.reports.search;

import java.util.Map;

import org.springframework.data.redis.connection.RedisStreamCommands.XAddOptions;
import org.springframework.data.redis.connection.stream.StreamRecords;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

import lombok.extern.slf4j.Slf4j;

/**
 * Publishes report records to Rider_SearchAPI's index through the shared Redis stream it consumes (at least once,
 * asynchronous). The report service keeps no index of its own: search and its sync belong to the search service, and the screens
 * read through it. Best effort: a failure is logged and never reaches the caller, and the index catches up the next time that
 * record is saved.
 */
@Slf4j
@Service
public class ReportsSearchIndexer {

    static final String OPERATION_INDEX = "INDEX";
    static final String OPERATION_DELETE = "DELETE";

    private final StringRedisTemplate redis;
    private final ReportsSearchProperties properties;
    private final ObjectMapper objectMapper;

    public ReportsSearchIndexer(StringRedisTemplate redis, ReportsSearchProperties properties, ObjectMapper objectMapper) {
        this.redis = redis;
        this.properties = properties;
        this.objectMapper = objectMapper;
    }

    /** Publishes a record that was just saved; a type that is not indexed, or a record without an id, is ignored. */
    public void index(Object entity) {
        ReportsSearchSlots.of(entity).ifPresent(indexable -> {
            try {
                publish(OPERATION_INDEX, indexable.model(), indexable.key(), objectMapper.writeValueAsString(indexable.slots()));
            } catch (JsonProcessingException | RuntimeException e) {
                log.warn("search.index.failed model={} key={} reason={}", indexable.model(), indexable.key(), e.getClass().getSimpleName());
            }
        });
    }

    /** Removes a record from the index (it was deleted). */
    public void remove(String model, String key) {
        try {
            publish(OPERATION_DELETE, model, key, "");
        } catch (RuntimeException e) {
            log.warn("search.delete.failed model={} key={} reason={}", model, key, e.getClass().getSimpleName());
        }
    }

    private void publish(String operation, String model, String key, String payload) {
        if (!properties.isIndexingEnabled()) {
            return;
        }
        redis.opsForStream().add(StreamRecords.string(Map.of(
                "operation", operation,
                "model", model,
                "modelKey", key,
                "payload", payload)).withStreamKey(properties.getStreamName()),
                XAddOptions.maxlen(properties.getStreamMaxLength()).approximateTrimming(true));
    }
}
