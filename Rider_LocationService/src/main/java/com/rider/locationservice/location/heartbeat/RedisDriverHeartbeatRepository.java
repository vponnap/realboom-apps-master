package com.rider.locationservice.location.heartbeat;

import com.rider.locationservice.geo.DriverRedisKeys;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.OptionalLong;
import java.util.Set;

/** Redis sorted-set implementation: member = driver id, score = last ping in epoch milliseconds. */
@Repository
@RequiredArgsConstructor
public class RedisDriverHeartbeatRepository implements DriverHeartbeatRepository {

    private final StringRedisTemplate redisTemplate;

    @Override
    public void touch(String driverId, long epochMs) {
        redisTemplate.opsForZSet().add(DriverRedisKeys.LAST_PING_ZSET, driverId, epochMs);
    }

    @Override
    public OptionalLong lastSeen(String driverId) {
        Double score = redisTemplate.opsForZSet().score(DriverRedisKeys.LAST_PING_ZSET, driverId);
        return score == null ? OptionalLong.empty() : OptionalLong.of(score.longValue());
    }

    @Override
    public List<String> findSilentSince(long cutoffMs, int limit) {
        Set<String> ids = redisTemplate.opsForZSet()
                .rangeByScore(DriverRedisKeys.LAST_PING_ZSET, 0, cutoffMs, 0, limit);
        return ids == null ? List.of() : List.copyOf(ids);
    }

    @Override
    public void remove(String driverId) {
        redisTemplate.opsForZSet().remove(DriverRedisKeys.LAST_PING_ZSET, driverId);
    }
}
