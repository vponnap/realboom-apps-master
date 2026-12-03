package com.railcab.train.account;

import com.railcab.train.common.TrainException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import java.util.Locale;

/**
 * Server-side proof that a user controls an IRCTC login: set when IRCTC's own OTP for that login was
 * verified by that user, required (and consumed) when the login is linked. Key:
 * {@code train:irctc-link-verified:<userId>:<lowercase login>}, valid for 15 minutes. Fails closed: a
 * Redis outage means "not verified" or a 503, never an accidental pass.
 */
@Component
public class IrctcLinkVerificationStore {
    private static final Logger log = LoggerFactory.getLogger(IrctcLinkVerificationStore.class);

    private final StringRedisTemplate redis;

    /**
     * Creates the store.
     *
     * @param redis Redis template
     */
    public IrctcLinkVerificationStore(StringRedisTemplate redis) {
        this.redis = redis;
    }

    /**
     * Records that the user verified the login.
     *
     * @param userId the UAM user id
     * @param login  the IRCTC login
     */
    public void markVerified(String userId, String login) {
        try {
            redis.opsForValue().set(key(userId, login), "1", IrctcAccountConstants.LINK_VERIFIED_TTL);
        } catch (RuntimeException e) {
            throw unavailable(e);
        }
    }

    /**
     * Whether a verification is currently recorded (does not consume it).
     *
     * @param userId the UAM user id
     * @param login  the IRCTC login
     * @return true when verified and not expired
     */
    public boolean isVerified(String userId, String login) {
        try {
            return Boolean.TRUE.equals(redis.hasKey(key(userId, login)));
        } catch (RuntimeException e) {
            throw unavailable(e);
        }
    }

    /**
     * Consumes the verification atomically: exactly one caller gets {@code true}.
     *
     * @param userId the UAM user id
     * @param login  the IRCTC login
     * @return true when a verification existed and was removed
     */
    public boolean consume(String userId, String login) {
        try {
            return Boolean.TRUE.equals(redis.delete(key(userId, login)));
        } catch (RuntimeException e) {
            throw unavailable(e);
        }
    }

    /**
     * Builds the Redis key.
     *
     * @param userId the UAM user id
     * @param login  the IRCTC login
     * @return the key
     */
    static String key(String userId, String login) {
        return IrctcAccountConstants.LINK_VERIFIED_KEY_PREFIX + userId + ":" + login.trim().toLowerCase(Locale.ROOT);
    }

    private static TrainException unavailable(RuntimeException e) {
        log.warn("[irctc-link] verification store unavailable: {}", e.getClass().getSimpleName());
        return new TrainException("Service temporarily unavailable, try again shortly", HttpStatus.SERVICE_UNAVAILABLE);
    }
}
