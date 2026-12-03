package com.rider.dispatchservice.driver.model;

import java.io.Serializable;
import java.util.Objects;

/**
 * The monolith's driver_fcm_tokens table has no primary key column — it's a plain
 * (driver_id, fcm_token) pair with a secondary index on driver_id. JPA requires an
 * identifier, so this composite key uses exactly those two columns (their natural
 * uniqueness) rather than introducing a synthetic surrogate column the verbatim
 * schema doesn't have.
 */
public class DriverFcmTokenId implements Serializable {
    private String driverId;
    private String fcmToken;

    public DriverFcmTokenId() {
    }

    public DriverFcmTokenId(String driverId, String fcmToken) {
        this.driverId = driverId;
        this.fcmToken = fcmToken;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof DriverFcmTokenId that)) return false;
        return Objects.equals(driverId, that.driverId) && Objects.equals(fcmToken, that.fcmToken);
    }

    @Override
    public int hashCode() {
        return Objects.hash(driverId, fcmToken);
    }
}
