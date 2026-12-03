package com.rider.admin.driver.service;

/** Background-verification (BGV) values of the admin driver rows, and the row fields they are read from. */
public final class DriverBgvConstants {

    /** Row field carrying the BGV status. */
    public static final String BGV_STATUS_FIELD = "bgv_status";
    /** Row fields carrying the driver's account id (the Dispatch id is the UAM user id onboarding stores as the subject). */
    public static final String DISPATCH_ID_FIELD = "dispatch_driver_id";
    public static final String ID_FIELD = "id";

    /** Not verified yet. */
    public static final String PENDING = "pending";
    /** An admin cleared it by hand (Clear BGV). */
    public static final String CLEARED = "cleared";
    /** Onboarding approved the driver after every review step (documents and final approval). */
    public static final String COMPLETED = "completed";
    /** Onboarding could not be asked just now, so it is not known whether verification finished. */
    public static final String UNKNOWN = "unknown";

    private DriverBgvConstants() {
    }
}
