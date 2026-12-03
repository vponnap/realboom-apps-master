package com.railcab.wallet.application;

import com.railcab.wallet.config.WalletProperties;
import org.springframework.stereotype.Component;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.HexFormat;

/**
 * Signs what is sent for approval, so only a request the wallet itself created can ever be posted: the approval service
 * keeps what it is given and sends it back, and anyone could craft a request of their own; the signature (HMAC-SHA-256 with
 * the wallet's shared secret) is what tells the wallet it is genuine and unchanged.
 */
@Component
public class ApprovalSigner {

    private final byte[] key;

    @org.springframework.beans.factory.annotation.Autowired
    public ApprovalSigner(WalletProperties properties) {
        this(properties.auth().jwtSecret());
    }

    /** @param secret the shared secret the signature is made with */
    public ApprovalSigner(String secret) {
        this.key = (secret == null ? "" : secret).getBytes(StandardCharsets.UTF_8);
    }

    /** The signature of the given fields, in order. */
    public String sign(String... fields) {
        try {
            Mac mac = Mac.getInstance(ApprovalConstants.HMAC_ALGORITHM);
            mac.init(new SecretKeySpec(key.length == 0 ? new byte[] {0} : key, ApprovalConstants.HMAC_ALGORITHM));
            return HexFormat.of().formatHex(mac.doFinal(framed(fields).getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Cannot sign", e);
        }
    }

    /** Each field is written with its length in front, so no choice of field values can make two different requests sign alike. */
    private static String framed(String... fields) {
        StringBuilder out = new StringBuilder();
        for (String field : fields) {
            String value = field == null ? "" : field;
            out.append(value.length()).append(':').append(value).append(';');
        }
        return out.toString();
    }

    /** True when {@code signature} is the signature of the fields (compared in constant time). */
    public boolean verify(String signature, String... fields) {
        return signature != null && MessageDigest.isEqual(sign(fields).getBytes(StandardCharsets.UTF_8), signature.getBytes(StandardCharsets.UTF_8));
    }
}
