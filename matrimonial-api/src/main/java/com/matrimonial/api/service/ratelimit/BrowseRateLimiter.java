package com.matrimonial.api.service.ratelimit;

import com.matrimonial.api.config.BrowseRateLimitProperties;
import com.matrimonial.api.exception.TooManyRequestsException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.Duration;

/** Refuses a customer who browses profiles, searches or fetches photos faster than the configured limits (HTTP 429). */
@Component
@RequiredArgsConstructor
public class BrowseRateLimiter {

    private static final Duration MINUTE = Duration.ofMinutes(1);
    private static final Duration DAY = Duration.ofDays(1);

    private final RateLimiterService limiter;
    private final BrowseRateLimitProperties properties;

    public void checkProfileView(String userId) {
        if (!properties.isEnabled()) {
            return;
        }
        consume("browse-profile-min:" + userId, properties.getProfileViewsPerMinute(), MINUTE);
        consume("browse-profile-day:" + userId, properties.getProfileViewsPerDay(), DAY);
    }

    public void checkSearch(String userId) {
        if (properties.isEnabled()) {
            consume("browse-search-min:" + userId, properties.getSearchesPerMinute(), MINUTE);
        }
    }

    public void checkPhoto(String userId) {
        if (properties.isEnabled()) {
            consume("browse-photo-min:" + userId, properties.getPhotosPerMinute(), MINUTE);
        }
    }

    private void consume(String key, int capacity, Duration period) {
        if (!limiter.tryConsume(key, Math.max(capacity, 1), period)) {
            throw new TooManyRequestsException();
        }
    }
}
