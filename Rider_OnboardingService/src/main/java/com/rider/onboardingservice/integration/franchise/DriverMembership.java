package com.rider.onboardingservice.integration.franchise;

/**
 * A driver's membership of a franchise as Rider_FranchiseService answered it.
 *
 * @param created false when the same driver was already a member of the same franchise (an idempotent repeat)
 */
public record DriverMembership(String memberId, String franchiseId, String userId, boolean created) {
}
