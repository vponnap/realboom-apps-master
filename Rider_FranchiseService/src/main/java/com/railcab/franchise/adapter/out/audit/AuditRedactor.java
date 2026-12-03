package com.railcab.franchise.adapter.out.audit;

import static com.railcab.franchise.adapter.out.audit.AuditConstants.EMAIL;
import static com.railcab.franchise.adapter.out.audit.AuditConstants.MASK;
import static com.railcab.franchise.adapter.out.audit.AuditConstants.MAX_DETAIL_VALUE;
import static com.railcab.franchise.adapter.out.audit.AuditConstants.PHONE;
import static com.railcab.franchise.adapter.out.audit.AuditConstants.SECRET_KEY;

/**
 * Pure redaction applied to audit values before they are stored in the outbox: values under secret-looking keys are replaced with
 * {@code ***}, e-mail addresses and phone numbers inside text are masked, and the size is capped.
 */
final class AuditRedactor {

    private AuditRedactor() {
    }

    /** True when the key names a credential or secret. */
    static boolean isSecretKey(String key) {
        return key != null && SECRET_KEY.matcher(key).matches();
    }

    /** Value to store for {@code key}: the mask for a secret key, otherwise the text with contacts masked and capped. */
    static String redactValue(String key, String value) {
        if (value == null) {
            return null;
        }
        return isSecretKey(key) ? MASK : text(value);
    }

    /** Masks e-mail addresses and phone numbers in free text and caps its length. */
    static String text(String value) {
        if (value == null) {
            return null;
        }
        String masked = PHONE.matcher(EMAIL.matcher(value).replaceAll(MASK)).replaceAll(MASK);
        return masked.length() > MAX_DETAIL_VALUE ? masked.substring(0, MAX_DETAIL_VALUE) : masked;
    }
}
