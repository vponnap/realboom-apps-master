package com.railcab.searchsync.application.mapping;

import com.railcab.searchsync.domain.document.DocumentIds;
import com.railcab.searchsync.domain.document.SearchDocument;
import com.railcab.searchsync.domain.document.SearchSlots;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Port of Rider_SearchAPI's {@code SearchDocumentAssembler}: builds the document from the slot-keyed payload a service
 * would have published, with the same coercions (text via {@code String.valueOf}, amounts as double, numbers as long,
 * dates from an epoch-millis number or an ISO-8601 instant). {@code createdAt} comes from the payload or is "now";
 * {@code updatedAt} is always "now". {@code SlotDocumentAssemblerTest} pins this behaviour.
 */
public final class SlotDocumentAssembler {

    private SlotDocumentAssembler() {
    }

    /**
     * Assembles a document.
     *
     * @param model    the model code (as the service publishes it, upper case)
     * @param modelKey the key
     * @param payload  slot name to value, nulls allowed
     * @param now      the instant used for {@code updatedAt} and a missing {@code createdAt}
     * @return the document
     */
    public static SearchDocument assemble(String model, String modelKey, Map<String, Object> payload, Instant now) {
        boolean organizationOwned = com.railcab.searchsync.domain.document.ModelOwnershipRules.allowedFor(model).stream()
                .allMatch(com.railcab.searchsync.domain.job.Ownership::isOrganization);
        return assemble(model, modelKey, payload, now, organizationOwned);
    }

    public static SearchDocument assemble(String model, String modelKey, Map<String, Object> payload, Instant now,
                                          boolean organizationOwned) {
        Map<String, Object> slots = new LinkedHashMap<>();
        for (String slot : SearchSlots.ALL) {
            Object value = payload.get(slot);
            if (value == null) {
                continue;
            }
            SearchSlots.Kind kind = SearchSlots.kindOf(slot).orElseThrow();
            slots.put(slot, switch (kind) {
                case TEXT -> String.valueOf(value);
                case AMOUNT -> toDouble(value);
                case NUMBER -> toLong(value);
                case DATE, DATETIME, CREATED_AT -> toInstant(value);
            });
        }
        Object existingCreatedAt = payload.get(SearchSlots.CREATED_AT);
        Instant createdAt = existingCreatedAt != null ? toInstant(existingCreatedAt) : now;
        String owner = optionalText(payload.get(SearchSlots.OWNER_KEY));
        String tenant = optionalText(payload.get("tenantId"));
        if (organizationOwned) {
            if (tenant != null && owner != null && !tenant.equals(owner)) {
                throw new IllegalArgumentException("tenantId and ownerKey must identify the same organization for " + model);
            }
            tenant = tenant != null ? tenant : owner != null ? owner : "default";
            owner = tenant;
        }
        return new SearchDocument(DocumentIds.of(model, modelKey), model, modelKey, owner, tenant, slots, createdAt, now);
    }

    private static String optionalText(Object value) {
        String text = value == null ? null : String.valueOf(value).trim();
        return text == null || text.isEmpty() ? null : text;
    }

    private static Double toDouble(Object value) {
        return value instanceof Number number ? number.doubleValue() : Double.parseDouble(String.valueOf(value));
    }

    private static Long toLong(Object value) {
        return value instanceof Number number ? number.longValue() : Long.parseLong(String.valueOf(value));
    }

    private static Instant toInstant(Object value) {
        if (value instanceof Number number) {
            return Instant.ofEpochMilli(number.longValue());
        }
        return Instant.parse(String.valueOf(value));
    }
}
