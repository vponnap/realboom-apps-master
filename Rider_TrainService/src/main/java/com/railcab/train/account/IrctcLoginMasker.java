package com.railcab.train.account;

/** Masks IRCTC logins for log output; logins are personal data and must never be logged in clear. */
public final class IrctcLoginMasker {

    private IrctcLoginMasker() {
    }

    /**
     * Masks a login, keeping at most the first two characters.
     *
     * @param login the IRCTC login, may be null
     * @return e.g. {@code ro***}, or {@code ***} for blank or very short values
     */
    public static String mask(String login) {
        if (login == null || login.isBlank()) {
            return "***";
        }
        String trimmed = login.trim();
        if (trimmed.length() <= 3) {
            return "***";
        }
        return trimmed.substring(0, 2) + "***";
    }
}
