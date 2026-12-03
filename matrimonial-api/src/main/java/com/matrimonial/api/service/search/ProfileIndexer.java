package com.matrimonial.api.service.search;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.matrimonial.api.config.SearchProperties;
import com.matrimonial.api.domain.Profile;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.connection.stream.StreamRecords;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.util.Map;

/**
 * Publishes profile changes to Rider_SearchAPI's index through the shared Redis stream it consumes (at least once,
 * asynchronous). Best effort: a failure is logged and never reaches the caller, and the index catches up on the next change
 * to that profile (or a re-index, see {@link ProfileSearchReindexer}).
 */
@Service
public class ProfileIndexer {

    private static final Logger log = LoggerFactory.getLogger(ProfileIndexer.class);

    private final StringRedisTemplate redis;
    private final SearchProperties properties;
    private final ObjectMapper objectMapper;

    public ProfileIndexer(StringRedisTemplate redis, SearchProperties properties, ObjectMapper objectMapper) {
        this.redis = redis;
        this.properties = properties;
        this.objectMapper = objectMapper;
    }

    public void index(Profile profile) {
        if (profile == null || profile.getId() == null) {
            return;
        }
        try {
            publish(SearchConstants.OPERATION_INDEX, profile.getId(), objectMapper.writeValueAsString(ProfileSearchSlots.of(profile)));
        } catch (JsonProcessingException | RuntimeException e) {
            log.warn("search.index.failed profile={} reason={}", profile.getId(), e.getClass().getSimpleName());
        }
    }

    public void remove(String profileId) {
        try {
            publish(SearchConstants.OPERATION_DELETE, profileId, "");
        } catch (RuntimeException e) {
            log.warn("search.delete.failed profile={} reason={}", profileId, e.getClass().getSimpleName());
        }
    }

    private void publish(String operation, String profileId, String payload) {
        if (!properties.isIndexingEnabled()) {
            return;
        }
        redis.opsForStream().add(StreamRecords.string(Map.of(
                "operation", operation,
                "model", ProfileSearchFields.MODEL,
                "modelKey", profileId,
                "payload", payload)).withStreamKey(properties.getStreamName()));
    }
}
