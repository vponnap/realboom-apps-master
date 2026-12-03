package com.railcab.train.booking;

import com.railcab.train.config.TrainSecurityProperties;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Base64;

/**
 * Signs and verifies the links handed to the IRCTC web view. A signature binds the booking's
 * client transaction id, its one-time nonce and the purpose of the link
 * ({@code webview} or {@code return}), so a signature for one purpose cannot be replayed for another
 * and a new nonce invalidates every old link. Comparison is constant time.
 */
@Component
public class CallbackSigner {

    private final byte[] secret;

    /**
     * @param properties holds the callback secret
     */
    @Autowired
    public CallbackSigner(TrainSecurityProperties properties) {
        this(properties.callbackSecret());
    }

    /**
     * @param callbackSecret the HMAC secret; must not be blank
     */
    public CallbackSigner(String callbackSecret) {
        if (callbackSecret == null || callbackSecret.isBlank()) {
            throw new IllegalStateException("railcab.train.auth.callback-secret must be configured");
        }
        this.secret = callbackSecret.getBytes(StandardCharsets.UTF_8);
    }

    /**
     * @return the signature of the web view link for the booking
     */
    public String signWebview(String clientTxnId, String nonce) {
        return sign(clientTxnId, nonce, BookingConstants.CALLBACK_PURPOSE_WEBVIEW);
    }

    /**
     * @return the signature of the IRCTC return link for the booking
     */
    public String signReturn(String clientTxnId, String nonce) {
        return sign(clientTxnId, nonce, BookingConstants.CALLBACK_PURPOSE_RETURN);
    }

    /**
     * @return true when {@code signature} is the valid web view signature
     */
    public boolean verifyWebview(String clientTxnId, String nonce, String signature) {
        return matches(signWebview(clientTxnId, nonce), signature);
    }

    /**
     * @return true when {@code signature} is the valid return signature
     */
    public boolean verifyReturn(String clientTxnId, String nonce, String signature) {
        return matches(signReturn(clientTxnId, nonce), signature);
    }

    private String sign(String clientTxnId, String nonce, String purpose) {
        if (clientTxnId == null || nonce == null) {
            throw new IllegalArgumentException("clientTxnId and nonce are required");
        }
        try {
            Mac mac = Mac.getInstance(BookingConstants.CALLBACK_HMAC_ALGORITHM);
            mac.init(new SecretKeySpec(secret, BookingConstants.CALLBACK_HMAC_ALGORITHM));
            byte[] raw = mac.doFinal((clientTxnId + ":" + nonce + ":" + purpose).getBytes(StandardCharsets.UTF_8));
            return Base64.getUrlEncoder().withoutPadding().encodeToString(raw);
        } catch (java.security.GeneralSecurityException e) {
            throw new IllegalStateException("HMAC-SHA256 unavailable", e);
        }
    }

    private static boolean matches(String expected, String actual) {
        if (actual == null) {
            return false;
        }
        return MessageDigest.isEqual(expected.getBytes(StandardCharsets.UTF_8), actual.getBytes(StandardCharsets.UTF_8));
    }
}
