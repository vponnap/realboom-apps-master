package com.railcab.searchsync.domain.document;

import java.time.Instant;
import java.util.Map;
import java.util.TreeMap;

/**
 * Engine-neutral search document, the equivalent of SearchAPI's {@code SearchDocument}: the id, the model, the owner key,
 * the slots that are set (typed: String, Double, Long, Instant) and the two audit instants.
 *
 * @param id        {@code model.toLowerCase() + ":" + modelKey}
 * @param model     the model code
 * @param modelKey  the key of the source row
 * @param ownerKey  organization/owner key, or null
 * @param slots     slot name to typed value; only slots with a value
 * @param createdAt created-at instant
 * @param updatedAt updated-at instant
 */
public record SearchDocument(String id, String model, String modelKey, String ownerKey, String tenantId, Map<String, Object> slots,
                             Instant createdAt, Instant updatedAt) {

    /** Compatibility constructor for documents that do not supply organization metadata. */
    public SearchDocument(String id, String model, String modelKey, String ownerKey, Map<String, Object> slots,
                          Instant createdAt, Instant updatedAt) {
        this(id, model, modelKey, ownerKey, null, slots, createdAt, updatedAt);
    }

    public SearchDocument {
        slots = slots == null ? Map.of() : java.util.Collections.unmodifiableMap(new TreeMap<>(slots));
    }
}
