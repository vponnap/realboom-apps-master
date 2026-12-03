package com.railcab.train.account;

import com.railcab.train.common.TrainException;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.http.HttpStatus;

import java.time.Duration;
import java.util.concurrent.atomic.AtomicLong;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class IrctcOtpGuardsTest {

    @Test
    void sixthOtpCallInTheWindowIsRefused() {
        AtomicLong counter = new AtomicLong();
        IrctcOtpRateLimiter limiter = new IrctcOtpRateLimiter(null, 5, 600) {
            @Override
            long increment(String key) {
                return counter.incrementAndGet();
            }
        };
        for (int i = 0; i < 5; i++) {
            limiter.acquire("send", "u1");
        }
        assertThatThrownBy(() -> limiter.acquire("send", "u1")).isInstanceOf(TrainException.class)
                .satisfies(t -> assertThat(((TrainException) t).getStatus()).isEqualTo(HttpStatus.TOO_MANY_REQUESTS));
    }

    @Test
    void limiterFailsClosedWhenRedisIsDown() {
        IrctcOtpRateLimiter limiter = new IrctcOtpRateLimiter(null, 5, 600) {
            @Override
            long increment(String key) {
                throw new IllegalStateException("redis down");
            }
        };
        assertThatThrownBy(() -> limiter.acquire("verify", "u1")).isInstanceOf(TrainException.class)
                .satisfies(t -> assertThat(((TrainException) t).getStatus()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE));
    }

    @Test
    @SuppressWarnings("unchecked")
    void verificationIsStoredUnderTheLowercaseKeyWithFifteenMinuteTtl() {
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        ValueOperations<String, String> ops = mock(ValueOperations.class);
        when(redis.opsForValue()).thenReturn(ops);
        IrctcLinkVerificationStore store = new IrctcLinkVerificationStore(redis);

        store.markVerified("u1", "Rohit@45");

        verify(ops).set("train:irctc-link-verified:u1:rohit@45", "1", Duration.ofMinutes(15));
    }

    @Test
    void consumeSucceedsOnlyWhenTheKeyExisted() {
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        when(redis.delete("train:irctc-link-verified:u1:rohit")).thenReturn(true, false);
        IrctcLinkVerificationStore store = new IrctcLinkVerificationStore(redis);

        assertThat(store.consume("u1", "ROHIT")).isTrue();
        assertThat(store.consume("u1", "ROHIT")).isFalse();
    }

    @Test
    void loginsAreMasked() {
        assertThat(IrctcLoginMasker.mask("Rohit@45")).isEqualTo("Ro***").doesNotContain("hit");
        assertThat(IrctcLoginMasker.mask("ab")).isEqualTo("***");
        assertThat(IrctcLoginMasker.mask(null)).isEqualTo("***");
    }
}
