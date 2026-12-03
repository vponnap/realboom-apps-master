package com.railcab.train.search;

import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;

import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class SearchRateLimiterLiveTest {

    @Test
    @SuppressWarnings("unchecked")
    void changedLimitAppliesToTheNextCheckWithoutRestart() {
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        when(redis.execute(any(RedisScript.class), anyList(), any(Object[].class))).thenReturn(10L);
        AtomicInteger limit = new AtomicInteger(5);
        SearchRateLimiter limiter = new SearchRateLimiter(redis, limit::get);

        assertThat(limiter.allow("1.2.3.4")).isFalse();   // count 10 > limit 5
        limit.set(20);                                     // live change
        assertThat(limiter.allow("1.2.3.4")).isTrue();    // count 10 <= limit 20, same instance
    }
}
