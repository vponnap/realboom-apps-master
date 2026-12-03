package com.railcab.franchise.domain.driver;

import java.time.Instant;

/** The ACTIVE franchise a driver rides for, with the moment the driver joined it. A franchise has no name of its own: it is shown under its code. */
public record DriverFranchise(String franchiseId, String code, Instant memberSince) {
}
