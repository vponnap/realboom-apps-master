package com.railcab.wallet.domain.model;

/** State of a hold. Expired holds are released and end up RELEASED. */
public enum HoldStatus {
    OPEN,
    CAPTURED,
    RELEASED
}
