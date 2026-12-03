package com.rider.rideservice.service;

import com.rider.rideservice.shared.exception.BookingException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.data.redis.core.script.RedisScript;

import java.time.Duration;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class RideLockServiceTest {

    private StringRedisTemplate redis;
    private ValueOperations<String, String> ops;
    private RideLockService lock;

    @SuppressWarnings("unchecked")
    @BeforeEach
    void setUp() {
        redis = mock(StringRedisTemplate.class);
        ops = mock(ValueOperations.class);
        when(redis.opsForValue()).thenReturn(ops);
        lock = new RideLockService(redis);
    }

    @Test
    void acquiredLockRunsActionAndReleasesWithToken() {
        when(ops.setIfAbsent(eq(RideLockConstants.LOCK_PREFIX + "r1"), any(), any(Duration.class))).thenReturn(true);
        String out = lock.withLock("r1", () -> "done");
        assertThat(out).isEqualTo("done");
        verify(redis).execute(any(RedisScript.class), eq(List.of(RideLockConstants.LOCK_PREFIX + "r1")), any(Object[].class));
        lock.shutdown();
    }

    @Test
    void contendedLockThrowsBookingExceptionAndNeverRunsAction() {
        when(ops.setIfAbsent(any(), any(), any(Duration.class))).thenReturn(false);
        boolean[] ran = {false};
        assertThatThrownBy(() -> lock.withLock("r1", () -> ran[0] = true))
                .isInstanceOf(BookingException.class).hasMessageContaining("r1");
        assertThat(ran[0]).isFalse();
        verify(redis, never()).execute(any(RedisScript.class), anyList(), any(Object[].class));
    }

    @Test
    void lockIsReleasedEvenWhenActionThrows_andReleaseFailureIsSwallowed() {
        when(ops.setIfAbsent(any(), any(), any(Duration.class))).thenReturn(true);
        when(redis.execute(any(RedisScript.class), anyList(), any(Object[].class))).thenThrow(new RuntimeException("redis down"));
        assertThatThrownBy(() -> lock.withLock("r2", () -> { throw new IllegalStateException("boom"); }))
                .isInstanceOf(IllegalStateException.class).hasMessage("boom");
        verify(redis).execute(any(RedisScript.class), anyList(), any(Object[].class));
    }
}
