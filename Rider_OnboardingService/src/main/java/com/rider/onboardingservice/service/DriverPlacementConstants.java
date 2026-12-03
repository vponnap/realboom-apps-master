package com.rider.onboardingservice.service;

/** Rules and messages of placing a driver submission in an organization and a franchise ({@link DriverPlacementService}). */
public final class DriverPlacementConstants {

    /** Shape of a franchise id accepted from a request (Franchise ids are UUIDs; the column is 64 characters). */
    public static final String FRANCHISE_ID_PATTERN = "^[A-Za-z0-9_\\-]{1,64}$";

    public static final String MSG_TYPE_NOT_DRIVER = "This onboarding type does not take a franchise.";
    public static final String MSG_FRANCHISE_NEEDS_ORGANIZATION = "A franchise can only be chosen together with an organization.";
    public static final String MSG_FRANCHISE_INVALID = "franchiseId is not valid.";
    public static final String MSG_FRANCHISE_NOT_AVAILABLE =
            "The selected franchise is not an active driver franchise of this organization.";
    public static final String MSG_FRANCHISE_REQUIRED = "franchiseId is required.";
    public static final String MSG_FRANCHISE_NOT_FOUND = "Franchise not found";
    public static final String MSG_NO_ORGANIZATION = "Your session is not associated with an organization.";
    public static final String MSG_SUBMISSION_CREATED = "Onboarding submission created.";

    private DriverPlacementConstants() {
    }
}
