package com.rider.rideservice.service;

import com.rider.rideservice.shared.exception.BookingException;
import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

/**
 * Distributed lock guarding ride state-transition critical sections (e.g. two concurrent
 * assign-driver calls, or an assign racing a cancel). JPA optimistic locking
 * (RideRequestEntity.version) already prevents double-write correctness-wise; this only fails
 * fast under concurrency instead of racing to a wasted DB write and an
 * OptimisticLockingFailureException. Ported from the monolith's RideLockService, then hardened
 * against two known plain-SETNX correctness gaps:
 * <p>
 * 1. <b>Fencing token.</b> The lock value is a random token unique to this acquisition, not a
 * constant. Release (and renewal) uses a Lua script to atomically check-then-act on that token,
 * so this holder can never delete or extend a lock that a different holder has since acquired
 * after this one expired — a plain GET-then-DEL from application code would be racy (TOCTOU).
 * <p>
 * 2. <b>Lease renewal.</b> A background heartbeat extends the TTL every third of the lease
 * while the critical section is still running, so an operation that runs long (GC pause, slow
 * DB) does not have its lock silently expire out from under it mid-operation — the classic
 * Redlock "lease shorter than the critical section" gap. The heartbeat runs on a single shared
 * scheduler; at very high throughput this scheduler itself becomes the thing to watch, but for
 * this service's short (single ride, low-millisecond) critical sections it is not a bottleneck
 * in practice.
 */
@Service
@Slf4j
public class RideLockService {

    private static final DefaultRedisScript<Long> RELEASE_SCRIPT = new DefaultRedisScript<>(
            "if redis.call('get', KEYS[1]) == ARGV[1] then return redis.call('del', KEYS[1]) else return 0 end",
            Long.class);

    private static final DefaultRedisScript<Long> EXTEND_SCRIPT = new DefaultRedisScript<>(
            "if redis.call('get', KEYS[1]) == ARGV[1] then return redis.call('expire', KEYS[1], ARGV[2]) else return 0 end",
            Long.class);

    private final StringRedisTemplate stringRedisTemplate;
    private final ScheduledExecutorService renewalExecutor =
            Executors.newSingleThreadScheduledExecutor(r -> {
                Thread t = new Thread(r, RideLockConstants.RENEWAL_THREAD_NAME);
                t.setDaemon(true);
                return t;
            });

    public RideLockService(StringRedisTemplate stringRedisTemplate) {
        this.stringRedisTemplate = stringRedisTemplate;
    }

    /**
     * Runs {@code action} while holding the per-ride lock, renewing it in the background for
     * as long as {@code action} runs, then releasing it (only if this call still owns it).
     * @throws BookingException if the lock is already held by another request.
     */
    public <T> T withLock(String rideId, Supplier<T> action) {
        String key = RideLockConstants.LOCK_PREFIX + rideId;
        String token = UUID.randomUUID().toString();

        boolean acquired = Boolean.TRUE.equals(
                stringRedisTemplate.opsForValue().setIfAbsent(key, token, RideLockConstants.LOCK_TTL));
        if (!acquired) {
            throw new BookingException("Ride " + rideId + " is currently being updated by another request. Please retry.");
        }

        ScheduledFuture<?> renewal = renewalExecutor.scheduleAtFixedRate(
                () -> extend(key, token),
                RideLockConstants.RENEWAL_INTERVAL.toMillis(), RideLockConstants.RENEWAL_INTERVAL.toMillis(), TimeUnit.MILLISECONDS);
        try {
            return action.get();
        } finally {
            renewal.cancel(false);
            release(key, token);
        }
    }

    private void extend(String key, String token) {
        try {
            Long result = stringRedisTemplate.execute(EXTEND_SCRIPT, List.of(key), token, String.valueOf(RideLockConstants.LOCK_TTL.getSeconds()));
            if (result == null || result == 0) {
                log.warn("Ride lock renewal no-op for key {} — lock already expired/reassigned", key);
            }
        } catch (Exception e) {
            log.warn("Ride lock renewal failed for key {}: {}", key, e.getMessage());
        }
    }

    private void release(String key, String token) {
        try {
            stringRedisTemplate.execute(RELEASE_SCRIPT, List.of(key), token);
        } catch (Exception e) {
            log.warn("Ride lock release failed for key {} (will self-expire via TTL): {}", key, e.getMessage());
        }
    }

    @PreDestroy
    void shutdown() {
        renewalExecutor.shutdownNow();
    }
}
