package com.railcab.franchise.adapter.out.audit;

import java.time.Clock;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.util.StringUtils;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.railcab.franchise.domain.audit.AuditRecorder;

/**
 * Turns a business change into a central audit event and hands it to the durable outbox. Only the fields that changed are sent
 * (as {@code before.<field>} and {@code after.<field>}), values are redacted (secret-looking keys masked, e-mail and phone masked,
 * values capped) and the audit service's limits on subject and reason formats are respected. Never throws.
 */
public class CentralAuditRecorder implements AuditRecorder {

    private static final Logger log = LoggerFactory.getLogger(CentralAuditRecorder.class);
    private static final String CORRELATION_KEY = "correlationId";
    private static final ObjectMapper MAPPER = new ObjectMapper().findAndRegisterModules()
            .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);

    private final AuditPublisher publisher;
    private final Clock clock;

    CentralAuditRecorder(AuditPublisher publisher, Clock clock) {
        this.publisher = publisher;
        this.clock = clock;
    }

    @Override
    public void record(Change change) {
        try {
            publisher.publish(toEvent(change));
        } catch (RuntimeException e) {
            log.warn("franchise.audit.record-failed reason={}", e.toString());
        }
    }

    AuditEvent toEvent(Change change) {
        return new AuditEvent(UUID.randomUUID().toString(), AuditConstants.EVENT_TYPE_DOMAIN, clock.instant(), AuditConstants.SOURCE_SERVICE,
                blankToNull(change.actorUserId()), AuditConstants.FEATURE, AuditConstants.MODULE, AuditConstants.OUTCOME_SUCCESS,
                blankToNull(MDC.get(CORRELATION_KEY)), blankToNull(change.tenantId()),
                upperSnake(change.subjectType(), AuditConstants.MAX_SUBJECT_TYPE), subjectId(change.subjectId()),
                upperSnake(change.action(), AuditConstants.MAX_REASON_CODE), details(change));
    }

    private static Map<String, Object> details(Change change) {
        Map<String, Object> out = new LinkedHashMap<>();
        put(out, AuditConstants.DETAIL_ACTION, change.action());
        Map<String, String> before = flatten(change.before());
        Map<String, String> after = flatten(change.after());
        Map<String, String> keys = new LinkedHashMap<>();
        before.keySet().forEach(k -> keys.put(k, k));
        after.keySet().forEach(k -> keys.put(k, k));
        for (String key : keys.keySet()) {
            if (Objects.equals(before.get(key), after.get(key))) {
                continue;
            }
            putRedacted(out, AuditConstants.DETAIL_BEFORE_PREFIX, key, before.get(key));
            putRedacted(out, AuditConstants.DETAIL_AFTER_PREFIX, key, after.get(key));
        }
        return out;
    }

    private static void putRedacted(Map<String, Object> out, String prefix, String key, String value) {
        if (value == null) {
            return;
        }
        String cleaned = AuditConstants.DETAIL_KEY_INVALID.matcher(prefix + key).replaceAll("_");
        put(out, cleaned.length() > AuditConstants.MAX_DETAIL_KEY ? cleaned.substring(0, AuditConstants.MAX_DETAIL_KEY) : cleaned,
                AuditRedactor.redactValue(key, value));
    }

    private static void put(Map<String, Object> out, String key, String value) {
        if (!StringUtils.hasText(value) || out.size() >= AuditConstants.MAX_DETAILS) {
            return;
        }
        out.put(key, value.length() > AuditConstants.MAX_DETAIL_VALUE ? value.substring(0, AuditConstants.MAX_DETAIL_VALUE) : value);
    }

    /** A record or map as dotted keys to text values (lists get their index as a key part); null gives an empty map. */
    static Map<String, String> flatten(Object snapshot) {
        Map<String, String> out = new LinkedHashMap<>();
        if (snapshot != null) {
            Map<String, Object> tree = MAPPER.convertValue(snapshot, new TypeReference<Map<String, Object>>() { });
            walk("", tree, out);
        }
        return out;
    }

    private static void walk(String prefix, Object node, Map<String, String> out) {
        if (node instanceof Map<?, ?> map) {
            map.forEach((k, v) -> walk(prefix.isEmpty() ? String.valueOf(k) : prefix + "." + k, v, out));
        } else if (node instanceof List<?> list) {
            for (int i = 0; i < list.size(); i++) {
                walk(prefix + "." + i, list.get(i), out);
            }
        } else if (node != null) {
            out.put(prefix, String.valueOf(node));
        }
    }

    /** Upper-snake form of a free name, or null when nothing usable is left. */
    static String upperSnake(String raw, int max) {
        if (!StringUtils.hasText(raw)) {
            return null;
        }
        String cleaned = AuditConstants.NON_ALNUM.matcher(raw.trim()).replaceAll("_").toUpperCase(Locale.ROOT);
        cleaned = AuditConstants.EDGE_UNDERSCORES.matcher(cleaned).replaceAll("");
        if (cleaned.length() > max) {
            cleaned = cleaned.substring(0, max);
        }
        return AuditConstants.UPPER_SNAKE.matcher(cleaned).matches() ? cleaned : null;
    }

    static String subjectId(String raw) {
        if (!StringUtils.hasText(raw)) {
            return null;
        }
        String id = raw.trim();
        return id.length() <= AuditConstants.MAX_SUBJECT_ID && AuditConstants.SUBJECT_ID.matcher(id).matches() ? id : null;
    }

    private static String blankToNull(String s) {
        return StringUtils.hasText(s) ? s : null;
    }
}
