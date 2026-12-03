package com.rider.onboardingservice.integration.franchise;

import com.rider.onboardingservice.common.OnboardingCommonConstants;

/** Wire values of Rider_FranchiseService's internal driver endpoints, and the reviewer-facing failure texts. */
public final class FranchiseClientConstants {

    /** Relative to the franchise base URL (which ends at "/api/v1/franchise"). */
    public static final String FRANCHISE_OPTIONS_PATH = "/internal/drivers/franchise-options";
    public static final String DRIVER_FRANCHISE_PATH = "/internal/drivers/franchises/{franchiseId}";
    public static final String DRIVER_MEMBERSHIPS_PATH = "/internal/drivers/memberships";
    public static final String PARAM_TENANT_ID = "tenantId";
    public static final String TENANT_HEADER = OnboardingCommonConstants.TENANT_HEADER;

    /** Envelope fields of the franchise API. */
    public static final String FIELD_SUCCESS = "success";
    public static final String FIELD_RESPONSE_OBJECT = "responseObject";
    public static final String FIELD_MESSAGE = "message";

    /** Fields of an option, a franchise look-up and a membership. */
    public static final String FIELD_FRANCHISE_ID = "franchiseId";
    public static final String FIELD_CODE = "code";
    public static final String FIELD_NAME = "name";
    public static final String FIELD_CITY_ID = "cityId";
    public static final String FIELD_CITY_NAME = "cityName";
    public static final String FIELD_FOUND = "found";
    public static final String FIELD_OWNER_USER_ID = "ownerUserId";
    public static final String FIELD_MEMBER_ID = "memberId";
    public static final String FIELD_USER_ID = "userId";
    public static final String FIELD_PHONE = "phone";
    public static final String FIELD_EMAIL = "email";
    public static final String FIELD_CREATED = "created";

    /** Why the franchise membership step of an approval failed (kept on the submission as its rejection reason). */
    public static final String MSG_MEMBERSHIP_OTHER_FRANCHISE = "Account and driver profile were created, but the driver already "
            + "belongs to another franchise of this organization. Move the driver in the franchise screens, then retry account setup.";
    public static final String MSG_MEMBERSHIP_FRANCHISE_UNAVAILABLE = "Account and driver profile were created, but the chosen "
            + "franchise is unknown or no longer active, so the driver could not be added to it.";
    public static final String MSG_MEMBERSHIP_UNREACHABLE = "Account and driver profile were created, but Rider_FranchiseService "
            + "could not be reached to add the driver to the franchise. Retry account setup.";
    public static final String MSG_MEMBERSHIP_NO_ORGANIZATION = "Account and driver profile were created, but the submission has "
            + "no organization, so the driver could not be added to the franchise.";

    private FranchiseClientConstants() {
    }
}
