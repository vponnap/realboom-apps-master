package com.rider.rideservice.service;

import java.util.Map;
import java.util.Set;

/** Fixed values of SOS alert handling. */
public final class SosConstants {

    public static final String STATUS_NEW = "NEW";
    public static final String STATUS_ACKNOWLEDGED = "ACKNOWLEDGED";
    public static final String STATUS_ESCALATED = "ESCALATED";
    public static final String STATUS_RESOLVED = "RESOLVED";

    /** Statuses an operator may move an alert to. */
    public static final Set<String> OPERATOR_TARGETS = Set.of(STATUS_ACKNOWLEDGED, STATUS_RESOLVED);

    /** Statuses an alert may be moved from, per target status. Resolved is final. */
    public static final Map<String, Set<String>> ALLOWED_SOURCES = Map.of(
            STATUS_ACKNOWLEDGED, Set.of(STATUS_NEW, STATUS_ESCALATED),
            STATUS_RESOLVED, Set.of(STATUS_NEW, STATUS_ACKNOWLEDGED, STATUS_ESCALATED));

    /** Largest page an operator may request. */
    public static final int MAX_PAGE_SIZE = 100;
    public static final int NOTE_MAX_LENGTH = 500;

    /** SOS alert user type of a customer (the only one whose emergency contact is notified). */
    public static final String USER_TYPE_CUSTOMER = "CUSTOMER";

    private SosConstants() {
    }
}
