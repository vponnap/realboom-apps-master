package com.railcab.train.account;

import com.railcab.train.common.TrainException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Per-user fixed-window limit on IRCTC OTP send and verify (default 5 per 10 minutes each). The
 * counter increment and its expiry run in one Lua script, so a crash between the two can never leave a
 * counter that never expires. Unlike the public search limiter this one fails closed: OTP endpoints
 * trigger SMS/e-mail to third parties and are a brute-force target, so when Redis is unreachable the
 * call is refused.
 */
@Component
public class IrctcOtpRateLimiter {
    private static final Logger log = LoggerFactory.getLogger(IrctcOtpRateLimiter.class);

    private static final DefaultRedisScript<Long> INCREMENT = new DefaultRedisScript<>(
            "local c = redis.call('INCR', KEYS[1]) "
                    + "if c == 1 then redis.call('EXPIRE', KEYS[1], ARGV[1]) end "
                    + "return c", Long.class);

    private final StringRedisTemplate redis;
    private final int maxPerWindow;
    private final int windowSeconds;

    /**
     * Creates the limiter.
     *
     * @param redis         Redis template
     * @param maxPerWindow  allowed calls per user and operation per window
     * @param windowSeconds window length in seconds
     */
    public IrctcOtpRateLimiter(StringRedisTemplate redis,
                               @Value("${railcab.train.rate-limit.irctc-otp-max:5}") int maxPerWindow,
                               @Value("${railcab.train.rate-limit.irctc-otp-window-seconds:600}") int windowSeconds) {
        this.redis = redis;
        this.maxPerWindow = maxPerWindow;
        this.windowSeconds = windowSeconds;
    }

    /**
     * Counts one call and refuses it when the user is over the limit.
     *
     * @param operation {@link IrctcAccountConstants#OP_OTP_SEND} or {@link IrctcAccountConstants#OP_OTP_VERIFY}
     * @param userId    the UAM user id
     * @throws TrainException 429 over the limit, 503 when the limiter backend is unavailable
     */
    public void acquire(String operation, String userId) {
        String key = IrctcAccountConstants.OTP_RATE_LIMIT_KEY_PREFIX + operation + ":" + userId;
        long count;
        try {
            count = increment(key);
        } catch (RuntimeException e) {
            log.warn("[irctc-otp] rate limiter unavailable: {}", e.getClass().getSimpleName());
            throw new TrainException("Service temporarily unavailable, try again shortly", HttpStatus.SERVICE_UNAVAILABLE);
        }
        if (count > maxPerWindow) {
            throw new TrainException("Too many OTP attempts. Try again later.", HttpStatus.TOO_MANY_REQUESTS);
        }
    }

    /**
     * Atomically increments the counter, setting its expiry on first use.
     *
     * @param key Redis key
     * @return the new count
     */
    long increment(String key) {
        Long count = redis.execute(INCREMENT, List.of(key), String.valueOf(windowSeconds));
        if (count == null) {
            throw new IllegalStateException("Redis returned no counter");
        }
        return count;
    }
}
