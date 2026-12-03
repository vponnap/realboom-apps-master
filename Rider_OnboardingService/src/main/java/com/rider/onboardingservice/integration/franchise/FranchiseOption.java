package com.rider.onboardingservice.integration.franchise;

/**
 * A franchise a driver may join, as offered to applicants: only public data (no owner, no contact).
 *
 * @param franchiseId the id to send back with the submission
 * @param code        the franchise's short code
 * @param name        its display name
 * @param cityId      the city it operates in (may be null)
 * @param cityName    that city's name (may be null)
 */
public record FranchiseOption(String franchiseId, String code, String name, String cityId, String cityName) {
}
