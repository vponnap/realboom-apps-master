package com.railcab.wallet.domain.model;

/**
 * One person below a manager in the organization structure, at any depth.
 *
 * @param userId        UAM user id
 * @param displayName   the person's name, may be null
 * @param managerUserId the user id of the person they report to, or null when that person has no account
 */
public record TeamNode(String userId, String displayName, String managerUserId) {
}
