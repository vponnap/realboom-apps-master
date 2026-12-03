package com.railcab.train.booking;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.railcab.train.common.TrainException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

/**
 * JSON helpers for the booking features. IRCTC payloads are Jackson 2 {@link JsonNode}s while the
 * web layer serialises with Jackson 3, so anything returned to a client is first converted to plain
 * Java types (maps, lists, strings, numbers) here.
 */
@Component
public class BookingJson {

    private final ObjectMapper mapper;

    /**
     * @param mapper the shared Jackson 2 mapper
     */
    public BookingJson(ObjectMapper mapper) {
        this.mapper = mapper;
    }

    /**
     * @return the underlying mapper
     */
    public ObjectMapper mapper() {
        return mapper;
    }

    /**
     * Converts a JSON tree to plain Java types.
     *
     * @param node a tree, may be null
     * @return maps / lists / scalars, or null
     */
    public Object toPlain(JsonNode node) {
        if (node == null || node.isNull() || node.isMissingNode()) {
            return null;
        }
        return mapper.convertValue(node, Object.class);
    }

    /**
     * Parses stored JSON text, returning null when absent or malformed.
     *
     * @param raw JSON text
     * @return the tree or null
     */
    public JsonNode parseOrNull(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            return mapper.readTree(raw);
        } catch (Exception e) {
            return null;
        }
    }

    /**
     * Parses stored JSON text, returning an empty object when absent or malformed.
     *
     * @param raw JSON text
     * @return the tree, never null
     */
    public JsonNode parseOrEmptyObject(String raw) {
        JsonNode n = parseOrNull(raw);
        return n == null ? mapper.createObjectNode() : n;
    }

    /**
     * Serialises a value to JSON text.
     *
     * @param value the value
     * @return JSON text
     * @throws TrainException 500 when it cannot be serialised
     */
    public String write(Object value) {
        try {
            return mapper.writeValueAsString(value);
        } catch (Exception e) {
            throw new TrainException("Failed to serialise payload", HttpStatus.INTERNAL_SERVER_ERROR);
        }
    }
}
