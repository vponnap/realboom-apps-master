package com.railcab.franchise.domain.driver;

import java.time.Instant;

/**
 * A driver who rides for a franchise: one ACTIVE {@code franchise_member} row of type DRIVER. {@code email} and {@code phone} may
 * be null (a driver may have no email).
 */
public record DriverMember(String memberId, String franchiseId, String userId, String name, String phone, String email,
                           Instant onboardedAt) {
}
