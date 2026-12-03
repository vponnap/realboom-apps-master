package com.railcab.franchise.domain.eventtype;

import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * The catalog as one organization sees it: every shared code, where the organization has its own row with the same code that row
 * wins (it may switch the code off there or describe it differently), plus the organization's own codes. Sorted by application, then
 * code.
 */
public final class EventTypeCatalogView {

    private final Map<String, EventType> byCode;

    private EventTypeCatalogView(Map<String, EventType> byCode) {
        this.byCode = byCode;
    }

    /** The view of the given rows (shared and one organization's). */
    public static EventTypeCatalogView of(Collection<EventType> rows) {
        Map<String, EventType> merged = new LinkedHashMap<>();
        rows.stream().filter(EventType::shared).forEach(row -> merged.put(row.code(), row));
        rows.stream().filter(row -> !row.shared()).forEach(row -> merged.put(row.code(), row));
        return new EventTypeCatalogView(merged);
    }

    /** The event type in force for a code. */
    public Optional<EventType> find(String code) {
        return Optional.ofNullable(byCode.get(code));
    }

    /** Every event type in force, by application then code. */
    public List<EventType> all() {
        return byCode.values().stream()
                .sorted(Comparator.comparing(EventType::applicationCode).thenComparing(EventType::code))
                .toList();
    }

    /** True when an active, location-based event type of the application is in force. */
    public boolean locationBased(String applicationCode) {
        return byCode.values().stream()
                .anyMatch(e -> e.active() && e.locationBased() && e.applicationCode().equalsIgnoreCase(applicationCode));
    }
}
