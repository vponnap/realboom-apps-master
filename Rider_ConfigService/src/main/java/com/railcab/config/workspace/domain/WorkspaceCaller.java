package com.railcab.config.workspace.domain;

/**
 * Who is calling: the organization of the session and the user. Both come from the token, never from a request body.
 *
 * @param tenantId organization of the session
 * @param userId   UAM user id
 */
public record WorkspaceCaller(String tenantId, String userId) {
}
