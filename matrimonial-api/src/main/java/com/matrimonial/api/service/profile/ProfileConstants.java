package com.matrimonial.api.service.profile;

import java.util.Set;

/** Fixed values of member profiles: age rules, preference defaults, referral codes and photo content types. */
public final class ProfileConstants {

    /** Youngest age a member may have. */
    public static final int MINIMUM_AGE = 18;
    public static final int DEFAULT_MIN_PREFERENCE_AGE = 18;
    public static final int DEFAULT_MAX_PREFERENCE_AGE = 99;

    public static final int REFERRAL_CODE_LENGTH = 8;
    /** Attempts to find an unused referral code before giving up. */
    public static final int MAX_REFERRAL_CODE_ATTEMPTS = 5;

    /** Content types a profile photo may have. */
    public static final Set<String> ALLOWED_PHOTO_CONTENT_TYPES = Set.of("image/jpeg", "image/png", "image/webp");

    private ProfileConstants() {
    }
}
