package com.matrimonial.api.service.ratelimit;

import io.github.bucket4j.Bandwidth;
import io.github.bucket4j.Bucket;
import io.github.bucket4j.Refill;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.concurrent.ConcurrentHashMap;

/**
 * In-memory token buckets keyed by an arbitrary caller-chosen string (e.g. "login-ip:1.2.3.4"
 * or "login-email:alice@example.com") - one bucket per distinct key, created lazily on first
 * use with the capacity/refill the caller asks for. Single-instance only: a multi-instance
 * deployment would need a distributed backend (Redis/Hazelcast) since each instance would
 * otherwise enforce its own separate limit - not needed yet at this app's current scale.
 */
@Service
public class RateLimiterService {

    private final ConcurrentHashMap<String, Bucket> buckets = new ConcurrentHashMap<>();

    public boolean tryConsume(String key, int capacity, Duration refillPeriod) {
        Bucket bucket = buckets.computeIfAbsent(key, k -> newBucket(capacity, refillPeriod));
        return bucket.tryConsume(1);
    }

    /** Clears every tracked bucket - called after an ops rate-limit settings change, since an
     * already-created bucket keeps its original capacity/refill for its lifetime otherwise. */
    public void resetAll() {
        buckets.clear();
    }

    private Bucket newBucket(int capacity, Duration refillPeriod) {
        Bandwidth limit = Bandwidth.classic(capacity, Refill.intervally(capacity, refillPeriod));
        return Bucket.builder().addLimit(limit).build();
    }
}
