package com.railcab.reports.configuration.cache;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.data.redis.connection.stream.ReadOffset;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@ConditionalOnProperty(prefix = "reports.redis.stream-init", name = "enabled", havingValue = "true", matchIfMissing = true)
@RequiredArgsConstructor
public class RedisStreamInitializer {

    private final RedisTemplate<String, Object> redisTemplate;

    @Async("reportSchedulerExecutor")
    @EventListener(ApplicationReadyEvent.class)
    public void initializeGroupAfterReady() {
        try {
            redisTemplate.opsForStream().createGroup("txn:stream", ReadOffset.latest(), "reverser");
        } catch (Exception ex) {
            // Ignore if already exists; keep startup resilient.
            log.debug("Redis stream group 'reverser' already exists or init skipped: {}", ex.getMessage());
        }
    }
}
