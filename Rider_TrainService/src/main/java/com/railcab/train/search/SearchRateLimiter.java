package com.railcab.train.search;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Fixed-window per-client limit for the public train search endpoints (guests can browse, so there
 * is no user id to key on). The counter increment and its expiry run in one Lua script, so a crash
 * between the two can never leave a key that never expires. The limit is read from {@link SearchSettings}
 * on every check, so a live change applies to the next request without a restart.
 */
@Component
public class SearchRateLimiter {
    private static final DefaultRedisScript<Long> INCREMENT = new DefaultRedisScript<>(
            "local c = redis.call('INCR', KEYS[1]) "
                    + "if c == 1 then redis.call('EXPIRE', KEYS[1], ARGV[1]) end "
                    + "return c", Long.class);

    private final StringRedisTemplate redis;
    private final SearchSettings settings;

    public SearchRateLimiter(StringRedisTemplate redis, SearchSettings settings) {
        this.redis = redis;
        this.settings = settings;
    }

    /** @return {@code true} while the client is within its limit. Fails open if Redis is unreachable. */
    public boolean allow(String clientKey) {
        String key = "train:search:rl:" + (clientKey == null || clientKey.isBlank() ? "unknown" : clientKey);
        try {
            Long count = redis.execute(INCREMENT, List.of(key), String.valueOf(SearchConstants.RATE_LIMIT_WINDOW_SECONDS));
            return count == null || count <= settings.searchRateLimitPerMinute();
        } catch (RuntimeException e) {
            return true;
        }
    }
}
