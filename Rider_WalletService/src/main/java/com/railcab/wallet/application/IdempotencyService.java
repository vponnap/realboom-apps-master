package com.railcab.wallet.application;

import com.railcab.wallet.domain.WalletDomainException;
import com.railcab.wallet.domain.WalletErrorCode;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

/** Validates Idempotency-Keys and hashes canonical requests. */
@Component
public class IdempotencyService {

    /**
     * @param key header value
     * @return the trimmed key
     * @throws WalletDomainException IDEMPOTENCY_KEY_REQUIRED when missing, VALIDATION_ERROR when too long
     */
    public String requireKey(String key) {
        if (key == null || key.isBlank()) {
            throw new WalletDomainException(WalletErrorCode.IDEMPOTENCY_KEY_REQUIRED,
                    "Header Idempotency-Key is required");
        }
        String trimmed = key.trim();
        if (trimmed.length() > WalletApplicationConstants.MAX_IDEMPOTENCY_KEY_LENGTH) {
            throw new WalletDomainException(WalletErrorCode.VALIDATION_ERROR,
                    "Idempotency-Key must be at most 100 characters");
        }
        return trimmed;
    }

    /**
     * SHA-256 (hex) of the parts joined with {@code |}; null parts hash as empty strings. A replay with the same
     * key but a different canonical request is refused with IDEMPOTENCY_CONFLICT.
     *
     * @param parts canonical request fields, operation name first
     * @return hex digest
     */
    public String hash(Object... parts) {
        StringBuilder canonical = new StringBuilder();
        for (int i = 0; i < parts.length; i++) {
            if (i > 0) {
                canonical.append(WalletApplicationConstants.HASH_SEPARATOR);
            }
            canonical.append(parts[i] == null ? "" : parts[i].toString());
        }
        try {
            MessageDigest digest = MessageDigest.getInstance(WalletApplicationConstants.HASH_ALGORITHM);
            return HexFormat.of().formatHex(digest.digest(canonical.toString().getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is not available", e);
        }
    }
}
