package com.rider.onboardingservice.integration.franchise;

/**
 * An active franchise of an organization that has the driver application: what a submission may be placed in.
 *
 * @param ownerUserId the UAM user id of the franchise's owner (used to check an owner onboards into their own franchise)
 */
public record DriverFranchise(String franchiseId, String code, String name, String ownerUserId) {
}
