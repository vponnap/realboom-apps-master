package com.railcab.wallet.domain.model;

/**
 * A person who reports directly to a manager, as the identity directory (Rider_UAM) knows them.
 *
 * @param userId      UAM user id
 * @param displayName the person's name, may be null
 */
public record TeamMember(String userId, String displayName) {
}
