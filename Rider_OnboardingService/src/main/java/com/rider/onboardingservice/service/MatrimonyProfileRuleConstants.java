package com.rider.onboardingservice.service;

import java.util.Set;

/**
 * The fixed values of the matrimony profile checks: the answer keys, the codes the matrimony API's profile accepts and the
 * messages. They mirror matrimonial-api's {@code CreateProfileRequest} and {@code DomainEnums}; the checks exist so a profile
 * the API would refuse is turned back at sign-up, before a login is created for it.
 */
final class MatrimonyProfileRuleConstants {

    static final String KEY_GENDER = "gender";
    static final String KEY_DATE_OF_BIRTH = "dateOfBirth";
    static final String KEY_MARITAL_STATUS = "maritalStatus";
    static final String KEY_HEIGHT_CM = "heightCm";

    /** Gender codes of the matrimony API. */
    static final Set<String> GENDERS = Set.of("MALE", "FEMALE");

    /** Marital status codes of the matrimony API. */
    static final Set<String> MARITAL_STATUSES = Set.of("NEVER_MARRIED", "DIVORCED", "WIDOWED", "AWAITING_DIVORCE");

    static final int MIN_HEIGHT_CM = 50;
    static final int MAX_HEIGHT_CM = 272;

    static final String MSG_GENDER = "is not a valid choice";
    static final String MSG_MARITAL_STATUS = "is not a valid choice";
    static final String MSG_DATE_INVALID = "must be a valid date (YYYY-MM-DD)";
    static final String MSG_DATE_NOT_PAST = "must be in the past";
    static final String MSG_TOO_YOUNG = "means you are younger than the minimum age of %d years";
    static final String MSG_HEIGHT = "must be a whole number from " + MIN_HEIGHT_CM + " to " + MAX_HEIGHT_CM + " cm";

    private MatrimonyProfileRuleConstants() {
    }
}
