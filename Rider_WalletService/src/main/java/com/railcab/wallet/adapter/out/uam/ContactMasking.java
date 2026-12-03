package com.railcab.wallet.adapter.out.uam;

/** Masks phone numbers and emails before they leave this service or reach a log line. */
public final class ContactMasking {

    private ContactMasking() {
    }

    /** @return {@code ******3210} style mask (last 4 digits), or null */
    public static String phone(String phone) {
        if (phone == null || phone.isBlank()) {
            return null;
        }
        String digits = phone.replaceAll("\\D", "");
        if (digits.length() <= UamClientConstants.PHONE_VISIBLE) {
            return UamClientConstants.MASK.repeat(digits.length());
        }
        int hidden = digits.length() - UamClientConstants.PHONE_VISIBLE;
        return UamClientConstants.MASK.repeat(hidden) + digits.substring(hidden);
    }

    /** @return {@code a***@example.com} style mask, or null */
    public static String email(String email) {
        if (email == null || email.isBlank()) {
            return null;
        }
        int at = email.indexOf(UamClientConstants.EMAIL_MARK);
        if (at <= 0) {
            return UamClientConstants.MASK.repeat(3);
        }
        return email.charAt(0) + UamClientConstants.MASK.repeat(3) + email.substring(at);
    }

    /** @return a masked lookup query (phone or email) for logs */
    public static String query(String query) {
        return query != null && query.contains(UamClientConstants.EMAIL_MARK) ? email(query) : phone(query);
    }
}
