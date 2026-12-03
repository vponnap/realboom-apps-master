package com.railcab.franchise.domain.driver;

/** What is recorded for a driver joining a franchise; {@code phone} and {@code email} may be null. */
public record NewDriver(String userId, String franchiseId, String name, String phone, String email) {
}
