package com.railcab.reports.htmltemplate.domain;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

/** Size and SHA-256 of a template body, as stored on the template and written to the audit trail. */
public final class HtmlBodyFingerprints {

    private HtmlBodyFingerprints() {
    }

    /** @return the body's size in UTF-8 bytes (0 for {@code null}) */
    public static int utf8Bytes(String body) {
        return body == null ? 0 : body.getBytes(StandardCharsets.UTF_8).length;
    }

    /** @return the lower-case hex SHA-256 of the body's UTF-8 bytes, or {@code null} for {@code null} */
    public static String sha256Hex(String body) {
        if (body == null) {
            return null;
        }
        try {
            MessageDigest digest = MessageDigest.getInstance(HtmlTemplateConstants.HASH_ALGORITHM);
            return HexFormat.of().formatHex(digest.digest(body.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException ex) {
            // SHA-256 is mandatory on every Java platform
            throw new IllegalStateException(ex);
        }
    }
}
