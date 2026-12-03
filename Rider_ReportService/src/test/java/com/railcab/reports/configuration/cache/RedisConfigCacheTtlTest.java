package com.railcab.reports.configuration.cache;

import org.junit.jupiter.api.Test;
import org.springframework.cache.Cache;
import org.springframework.cache.transaction.TransactionAwareCacheDecorator;
import org.springframework.data.redis.cache.RedisCache;
import org.springframework.data.redis.cache.RedisCacheManager;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

/** Every Redis cache entry expires: caches without their own TTL get the configurable default one. */
class RedisConfigCacheTtlTest {

    private RedisCacheManager cacheManager(Duration defaultTtl) {
        RedisConfig config = new RedisConfig();
        ReflectionTestUtils.setField(config, "defaultCacheTtl", defaultTtl);
        RedisCacheManager manager = (RedisCacheManager) config.cacheManager(mock(RedisConnectionFactory.class));
        manager.afterPropertiesSet();   // what Spring does for the bean: registers the named caches' own configurations
        return manager;
    }

    private static Duration ttlOf(RedisCacheManager manager, String cacheName) {
        // The manager is transaction-aware, so each cache comes wrapped in a decorator.
        Cache found = manager.getCache(cacheName);
        RedisCache cache = (RedisCache) (found instanceof TransactionAwareCacheDecorator decorator
                ? decorator.getTargetCache() : found);
        return cache.getCacheConfiguration().getTtlFunction().getTimeToLive("key", "value");
    }

    @Test
    void aCacheWithoutItsOwnTtlGetsTheDefault() {
        RedisCacheManager manager = cacheManager(Duration.ofMinutes(30));

        assertThat(ttlOf(manager, "Some_Entity_Cache")).isEqualTo(Duration.ofMinutes(30));
    }

    @Test
    void theDefaultIsConfigurable() {
        assertThat(ttlOf(cacheManager(Duration.ofMinutes(7)), "another-cache")).isEqualTo(Duration.ofMinutes(7));
    }

    @Test
    void namedCachesKeepTheirOwnTtl() {
        RedisCacheManager manager = cacheManager(Duration.ofMinutes(30));

        assertThat(ttlOf(manager, CacheNames.REPORT_CONFIG_PAGE)).isEqualTo(Duration.ofMinutes(5));
        assertThat(ttlOf(manager, CacheNames.REPORT_CONFIG_BY_ID)).isEqualTo(Duration.ofMinutes(15));
    }
}
