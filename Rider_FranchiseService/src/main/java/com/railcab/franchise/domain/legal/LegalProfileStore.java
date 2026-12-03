package com.railcab.franchise.domain.legal;

import java.time.Instant;
import java.util.Optional;

/** Port to the franchises' legal profiles; every call is limited to one organization. */
public interface LegalProfileStore {

    /** The saved profile of the franchise in the organization, empty when none has been saved. */
    Optional<LegalProfile> find(String tenantId, String franchiseId);

    /**
     * Saves the first profile of a franchise at version {@link LegalProfileConstants#FIRST_VERSION}, with its tax ids and addresses.
     *
     * @return false when the franchise already has a profile (nothing is changed)
     */
    boolean insert(String tenantId, String franchiseId, LegalProfile profile, String actorUserId, Instant now);

    /**
     * Replaces the profile, its tax ids and its addresses, and moves the version on by one, only when the stored version is
     * {@code expectedVersion}.
     *
     * @return false when there is no profile or its version differs (nothing is changed)
     */
    boolean update(String tenantId, String franchiseId, LegalProfile profile, long expectedVersion, String actorUserId, Instant now);
}
