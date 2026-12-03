package com.railcab.franchise.domain.eventtype;

import java.util.Locale;

import com.railcab.franchise.domain.FranchiseException;

/**
 * A kind of business event an application posts to the ledger and a commission plan may be set for (for example RIDE_COMPLETED of
 * BESTRIDE_RIDER_APP). A row with no {@code tenantId} is shared by every organization; an organization's own row either adds a code
 * or overrides the shared row with the same code. {@code locationBased} says the application's sales are routed by place.
 *
 * @param id              the row id
 * @param tenantId        the organization, or null for a shared row
 * @param code            upper case, digits and underscores
 * @param applicationCode the application (UAM application catalogue code) whose events these are
 * @param version         optimistic-lock version of the row
 */
public record EventType(String id, String tenantId, String code, String applicationCode, String description, boolean locationBased,
                        boolean active, long version) {

    public EventType {
        code = normalizedCode(code);
        applicationCode = normalized(applicationCode, "Application code", EventTypeConstants.APPLICATION_CODE_PATTERN);
        description = description == null ? "" : description.trim();
        if (description.length() > EventTypeConstants.MAX_DESCRIPTION) {
            throw FranchiseException.invalid("The description is longer than " + EventTypeConstants.MAX_DESCRIPTION + " characters");
        }
    }

    /** True for a row every organization shares. */
    public boolean shared() {
        return tenantId == null;
    }

    /** A code as the catalog keeps it (trimmed, upper case), refused when it is not one. */
    public static String normalizedCode(String code) {
        return normalized(code, "Event type", EventTypeConstants.CODE_PATTERN);
    }

    /** This event type with another description, place flag and state, keeping its identity. */
    public EventType withSettings(String newDescription, boolean newLocationBased, boolean newActive) {
        return new EventType(id, tenantId, code, applicationCode, newDescription, newLocationBased, newActive, version);
    }

    private static String normalized(String value, String label, String pattern) {
        String text = value == null ? "" : value.trim().toUpperCase(Locale.ROOT);
        if (!text.matches(pattern)) {
            throw FranchiseException.invalid(label + " must be upper case letters, digits and underscores: " + value);
        }
        return text;
    }
}
