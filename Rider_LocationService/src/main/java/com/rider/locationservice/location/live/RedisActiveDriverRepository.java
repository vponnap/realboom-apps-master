package com.rider.locationservice.location.live;

import com.rider.locationservice.geo.DriverRedisKeys;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Set;

/** Reads the {@code driver:lastping} sorted set (member = driver id, score = last ping epoch ms). */
@Repository
@RequiredArgsConstructor
public class RedisActiveDriverRepository implements ActiveDriverRepository {

    private final StringRedisTemplate redisTemplate;

    @Override
    public List<String> findActiveSince(long sinceMs, long offset, int limit) {
        Set<String> ids = redisTemplate.opsForZSet()
                .reverseRangeByScore(DriverRedisKeys.LAST_PING_ZSET, sinceMs, Double.POSITIVE_INFINITY, offset, limit);
        return ids == null ? List.of() : List.copyOf(ids);
    }

    @Override
    public long countActiveSince(long sinceMs) {
        Long count = redisTemplate.opsForZSet().count(DriverRedisKeys.LAST_PING_ZSET, sinceMs, Double.POSITIVE_INFINITY);
        return count == null ? 0L : count;
    }
}
