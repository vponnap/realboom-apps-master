package com.matrimonial.api.service.account;

import com.matrimonial.api.service.notification.NotificationConstants;

/** Fixed values of the phone verification flow; the code lifetime and the send limit are operational settings, not constants. */
public final class PhoneVerificationConstants {

    /** NMS event whose SMS template carries the code ({{code}}, {{minutes}}). */
    public static final String NMS_EVENT = "MATRIMONY_PHONE_OTP";
    public static final String NMS_CHANNEL_SMS = NotificationConstants.CHANNEL_SMS;
    public static final String VAR_CODE = "code";
    public static final String VAR_MINUTES = "minutes";

    public static final int CODE_DIGITS = 6;
    public static final int CODE_BOUND = 1_000_000;

    /** Wrong codes allowed within one code's lifetime before further tries are refused. */
    public static final int MAX_VERIFY_ATTEMPTS = 5;

    public static final String SEND_LIMIT_KEY_PREFIX = "phone-otp-send:";
    public static final String VERIFY_LIMIT_KEY_PREFIX = "phone-otp-verify:";

    private PhoneVerificationConstants() {
    }
}
