package com.railcab.config.qa.domain;

import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Recognises values and field names that must never be written into a studio case: bearer or basic credentials, JWTs,
 * private keys, and fields that hold a password, token or other secret. Sign-in is only by the auth profile of the case.
 * Pure and stateless.
 */
public final class QaSecretScan {

    private static final Pattern CREDENTIAL = Pattern.compile("(?i)\\b(bearer|basic)\\s+[A-Za-z0-9._~+/=-]{8,}");
    private static final Pattern JWT = Pattern.compile("eyJ[A-Za-z0-9_-]{8,}\\.[A-Za-z0-9_-]{8,}\\.[A-Za-z0-9_-]*");
    private static final Pattern PRIVATE_KEY = Pattern.compile("-----BEGIN [A-Z ]*PRIVATE KEY-----");
    private static final Pattern WORD_BREAK = Pattern.compile("(?<=[a-z0-9])(?=[A-Z])|[^A-Za-z0-9]+");
    private static final Set<String> SECRET_WORDS = Set.of("password", "passwd", "pwd", "passcode", "secret", "token", "apikey",
            "authorization", "credential", "credentials", "otp", "pin", "cvv", "cardnumber");

    private QaSecretScan() {
    }

    /** Whether the text looks like a bearer or basic credential, a JWT or a private key. */
    public static boolean looksLikeSecret(String value) {
        return value != null && (CREDENTIAL.matcher(value).find() || JWT.matcher(value).find() || PRIVATE_KEY.matcher(value).find());
    }

    /**
     * Whether a field, query or header name says its value is a secret (for example {@code password}, {@code newPassword},
     * {@code api_key}, {@code X-Api-Key}, {@code accessToken}, {@code card-number}).
     */
    public static boolean secretName(String name) {
        if (name == null) {
            return false;
        }
        String[] words = WORD_BREAK.split(name);
        for (int i = 0; i < words.length; i++) {
            String w = words[i].toLowerCase(Locale.ROOT);
            if (SECRET_WORDS.contains(w)) {
                return true;
            }
            String next = i + 1 < words.length ? words[i + 1].toLowerCase(Locale.ROOT) : "";
            if (("api".equals(w) && "key".equals(next)) || ("card".equals(w) && "number".equals(next))) {
                return true;
            }
        }
        return false;
    }
}
