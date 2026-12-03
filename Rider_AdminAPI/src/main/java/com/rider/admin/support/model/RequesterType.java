package com.rider.admin.support.model;

/** Who opened a self-service ticket: taken from the caller's role claims, never from the request. */
public enum RequesterType {
    CUSTOMER("USER"),
    DRIVER("DRIVER");

    private final String raisedByType;

    RequesterType(String raisedByType) {
        this.raisedByType = raisedByType;
    }

    /** The value the staff screen already shows in {@code raisedByType} (USER, DRIVER, VENDOR). */
    public String raisedByType() {
        return raisedByType;
    }
}
