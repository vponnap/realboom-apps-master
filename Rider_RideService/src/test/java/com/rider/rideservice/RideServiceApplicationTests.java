package com.rider.rideservice;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

@SpringBootTest
@ActiveProfiles("test")
class RideServiceApplicationTests {

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        // In-memory H2 in Postgres-compatibility mode — no live Postgres/Redis required to load context.
        registry.add("spring.datasource.url", () -> "jdbc:h2:mem:rideservice;MODE=PostgreSQL;DB_CLOSE_DELAY=-1");
        // The outbox drain SQL is PostgreSQL-only; it is tested on embedded PostgreSQL in DurableEventOutboxTest.
        registry.add("rider.outbox.enabled", () -> "false");
        registry.add("spring.datasource.driver-class-name", () -> "org.h2.Driver");
        registry.add("spring.jpa.hibernate.ddl-auto", () -> "create-drop");
        registry.add("spring.jpa.database-platform", () -> "org.hibernate.dialect.H2Dialect");
        registry.add("spring.flyway.enabled", () -> "false");
        registry.add("spring.data.redis.host", () -> "localhost");
        // RedisMessageListenerContainer (WebSocket relay) subscribes eagerly at startup, unlike
        // StringRedisTemplate's lazy Lettuce connection — opt out here so this context-load
        // smoke test still needs no live Redis, per this class's own design intent above.
        registry.add("rider.websocket-relay.enabled", () -> "false");
    }

    @Test
    void contextLoads() {
    }
}
