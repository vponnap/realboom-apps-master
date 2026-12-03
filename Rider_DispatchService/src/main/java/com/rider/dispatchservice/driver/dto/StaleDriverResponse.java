package com.rider.dispatchservice.driver.dto;

/**
 * Response of the internal stale-driver endpoint.
 *
 * @param driverId the driver the call was about
 * @param outcome  what Dispatch did
 */
public record StaleDriverResponse(String driverId, StaleDriverOutcome outcome) {
}
