package com.rider.dispatchservice.driver.model;

public enum RideRequestEventType {
    OFFERED,
    ACCEPTED,
    DECLINED,
    EXPIRED,
    /** The offer was closed because another driver accepted the ride first. */
    WITHDRAWN
}
