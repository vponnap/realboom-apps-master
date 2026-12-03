package com.railcab.wallet.domain.model;

/**
 * An active department of an organization and the user account of its head.
 *
 * @param unitId   department id
 * @param unitCode department code
 * @param unitName department name
 * @param userId   the head's user account
 * @param headName the head's name
 */
public record DepartmentHead(String unitId, String unitCode, String unitName, String userId, String headName) {
}
