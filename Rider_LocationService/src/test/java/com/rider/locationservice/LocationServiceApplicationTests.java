package com.rider.locationservice;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;

@SpringBootTest
@ActiveProfiles("dev")
@TestPropertySource(properties = {
        // Point Spring Data Redis at a port nothing is listening on. Redis connections are lazy
        // (no command is issued at context startup), so the context loads fine without a live
        // Redis — this test only proves wiring, not connectivity.
        "spring.data.redis.host=localhost",
        "spring.data.redis.port=16399"
})
class LocationServiceApplicationTests {

    @Test
    void contextLoads() {
    }
}
