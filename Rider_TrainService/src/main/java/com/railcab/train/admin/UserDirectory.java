package com.railcab.train.admin;

import java.util.Collection;
import java.util.Map;
import java.util.Optional;

/**
 * Port to the user store. Users live in UAM, not in this service, so admin rows are enriched through this
 * port. Implementations must never throw: a directory outage must degrade to rows without names.
 */
public interface UserDirectory {

    /**
     * @param userId the UAM user id
     * @return the user's summary, if known
     */
    Optional<UserSummary> find(String userId);

    /**
     * Batch lookup used by list views.
     *
     * @param ids user ids (duplicates and nulls allowed)
     * @return summaries keyed by user id; unknown ids are simply absent
     */
    Map<String, UserSummary> findAll(Collection<String> ids);
}
