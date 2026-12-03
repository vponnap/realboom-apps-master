package com.railcab.config.setting;

import java.util.Set;

import com.railcab.config.support.SupportContactConstants;

/** Keys of the STRING settings whose content has a format of its own (see {@link StringSettingValidator}). */
public final class StringSettingConstants {

    /** Settings holding a phone number in E.164 form (empty allowed). */
    public static final Set<String> PHONE_KEYS = Set.of(SupportContactConstants.PHONE_KEY, SupportContactConstants.WHATSAPP_KEY);

    /** Settings holding an email address (empty allowed). */
    public static final Set<String> EMAIL_KEYS = Set.of(SupportContactConstants.EMAIL_KEY);

    /** Settings holding an absolute http(s) web address (empty allowed). */
    public static final Set<String> URL_KEYS = Set.of("ride.share.baseUrl");

    private StringSettingConstants() {
    }
}
