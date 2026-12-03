package com.railcab.train.account;

import java.time.Duration;
import java.util.Set;

/** Constants for IRCTC account linking: statuses, IRCTC paths, Redis keys, limits. */
public final class IrctcAccountConstants {

    private IrctcAccountConstants() {
    }

    /** Status of a linked, usable account. */
    public static final String STATUS_ACTIVE = "ACTIVE";
    /** Status of an unlinked (soft-deleted) account. */
    public static final String STATUS_DELETED = "DELETED";

    /** IRCTC OTP types: B = both SMS and e-mail, E = e-mail, M = mobile. */
    public static final Set<String> OTP_TYPES = Set.of("B", "E", "M");
    /** Forgot request types: P = password, U = user details. */
    public static final Set<String> FORGOT_TYPES = Set.of("P", "U");

    /** Redis key prefix of the "this user proved ownership of this IRCTC login" marker. */
    public static final String LINK_VERIFIED_KEY_PREFIX = "train:irctc-link-verified:";
    /** How long an OTP verification stays usable for linking. */
    public static final Duration LINK_VERIFIED_TTL = Duration.ofMinutes(15);

    /** Redis key prefix of the OTP rate-limit counters. */
    public static final String OTP_RATE_LIMIT_KEY_PREFIX = "train:irctc-otp:rl:";
    /** Rate-limit operation name for OTP send. */
    public static final String OP_OTP_SEND = "send";
    /** Rate-limit operation name for OTP verify. */
    public static final String OP_OTP_VERIFY = "verify";

    /** Time limit for one IRCTC call made on behalf of the account screens. */
    public static final Duration IRCTC_TIMEOUT = Duration.ofSeconds(15);

    /** Path under the registration base URL: register. */
    public static final String PATH_REGISTER = "/register";
    /** Path under the registration base URL: pin details (append the pin). */
    public static final String PATH_PIN = "/pin/";
    /** Path under the registration base URL: country list. */
    public static final String PATH_COUNTRY = "/country";
    /** Path under the auth base URL. */
    public static final String PATH_CHECK_AVAILABILITY = "/checkUserAvailability";
    /** Path under the profile base URL: user status (append the login). */
    public static final String PATH_USER_STATUS = "/getUserStatus/";
    /** Path under the profile base URL: send OTP (append login / type). */
    public static final String PATH_OTP_SEND = "/getSMSeMailOTP/";
    /** Path under the profile base URL: verify OTP (append login / type). */
    public static final String PATH_OTP_VERIFY = "/verifySMSeMailOTP/";
    /** Path under the profile base URL: forgot details (append request type). */
    public static final String PATH_FORGOT = "/forgotDetails/";

    /** Pattern of an IRCTC login id. */
    public static final String LOGIN_PATTERN = "^[A-Za-z0-9@._-]+$";
    /** Pattern of an Indian PIN code. */
    public static final String PIN_PATTERN = "^\\d{6}$";

    /** Default message when IRCTC returns neither a status nor an error text. */
    public static final String DEFAULT_IRCTC_ERROR = "IRCTC error";
    /** Message when the linking proof is missing. */
    public static final String MSG_VERIFICATION_REQUIRED =
            "Verify the IRCTC id with the OTP sent by IRCTC before linking it.";
}
