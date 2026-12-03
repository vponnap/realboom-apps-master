package com.railcab.franchise.domain.demand;

import java.time.Instant;
import java.util.List;

/**
 * What the demand alert reads and remembers. Every read but {@link #tenantsWithVotesSince} is for one organization and never
 * returns another's places.
 */
public interface DemandAlertStore {

    /** A place that has reached the threshold for one application, with its own votes in the window. */
    record HotPlace(String locationId, String code, String name, String type, String applicationCode, long votes) {
    }

    /** The organizations with at least one vote cast at or after {@code since}, at most {@code max} of them. */
    List<String> tenantsWithVotesSince(Instant since, int max);

    /**
     * The organization's places with {@code threshold} or more votes for an application cast at or after {@code since}, that no
     * active franchise of the organization covers (the place or one above it) for that application, and that were not reported
     * at or after {@code repeatSince}. Most votes first, at most {@code limit}.
     */
    List<HotPlace> hotPlaces(String tenantId, Instant since, int threshold, Instant repeatSince, int limit);

    /**
     * Takes the right to report the place and application now: true for exactly one caller, and only when it was never
     * reported or last reported before {@code repeatSince}. Safe when several instances run the alert at once.
     */
    boolean claim(String tenantId, HotPlace place, Instant now, Instant repeatSince);
}
