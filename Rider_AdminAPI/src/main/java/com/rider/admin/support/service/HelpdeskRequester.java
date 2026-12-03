package com.rider.admin.support.service;

import com.rider.admin.support.model.RequesterType;

/**
 * The customer or driver calling the help desk, taken from the verified access token.
 *
 * @param userId   token subject
 * @param type     CUSTOMER or DRIVER, from the role claims
 * @param tenantId session organization (token {@code tenantId})
 * @param name     display name, may be null
 */
public record HelpdeskRequester(String userId, RequesterType type, String tenantId, String name) {
}
