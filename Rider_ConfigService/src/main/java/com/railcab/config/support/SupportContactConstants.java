package com.railcab.config.support;

import java.util.List;
import java.util.regex.Pattern;

/**
 * Keys and formats of the organization's support contacts (helpline phone, email and WhatsApp) the customer and
 * driver apps read from {@code GET /api/v1/config/public/support-contacts}. They are ordinary catalog settings, so
 * each organization sets its own and the shared value is the fallback.
 */
public final class SupportContactConstants {

    public static final String PHONE_KEY = "support.phone";
    public static final String EMAIL_KEY = "support.email";
    public static final String WHATSAPP_KEY = "support.whatsapp";

    /** Every contact key, in the order the public endpoint resolves them. */
    public static final List<String> KEYS = List.of(PHONE_KEY, EMAIL_KEY, WHATSAPP_KEY);

    /** E.164: a plus, a non-zero country digit, 8 to 15 digits in all, no spaces. */
    public static final Pattern E164 = Pattern.compile("^\\+[1-9]\\d{7,14}$");

    /** A plain single address (local@domain.tld); no display name, no spaces. */
    public static final Pattern EMAIL = Pattern.compile(
            "^[A-Za-z0-9.!#$%&'*+/=?^_`{|}~-]{1,64}@[A-Za-z0-9](?:[A-Za-z0-9-]{0,61}[A-Za-z0-9])?(?:\\.[A-Za-z0-9](?:[A-Za-z0-9-]{0,61}[A-Za-z0-9])?)+$");

    /** Prefix of the deployment defaults ({@link SupportContactProperties}). */
    public static final String PROPERTY_PREFIX = "railcab.config.support";
    /** Deployment default of {@link #PHONE_KEY} (env SUPPORT_PHONE). */
    public static final String DEFAULT_PHONE_PROPERTY = PROPERTY_PREFIX + ".default-phone";
    /** Deployment default of {@link #WHATSAPP_KEY} (env SUPPORT_WHATSAPP). */
    public static final String DEFAULT_WHATSAPP_PROPERTY = PROPERTY_PREFIX + ".default-whatsapp";
    /** Deployment default of {@link #EMAIL_KEY} (env SUPPORT_EMAIL). */
    public static final String DEFAULT_EMAIL_PROPERTY = PROPERTY_PREFIX + ".default-email";

    /** Public endpoint path below {@code /api/v1/config/public}. */
    public static final String PUBLIC_PATH = "/support-contacts";

    private SupportContactConstants() {
    }
}
