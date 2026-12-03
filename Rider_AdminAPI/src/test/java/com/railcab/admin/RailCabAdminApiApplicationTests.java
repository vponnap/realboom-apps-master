package com.rider.admin;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

/**
 * Starts the whole application context. The values below are throw-away test values for settings that have no default in the
 * application properties (they come from the environment or Jenkins credentials when the service really runs), so the test also
 * passes on a clean build machine; Eureka registration is turned off so no registry is needed.
 */
@SpringBootTest(properties = {
        "JWT_SECRET=test-only-jwt-secret-that-is-at-least-thirty-two-characters-long",
        "RIDER_INTERNAL_SERVICE_TOKEN=test-only-internal-token",
        "GATEWAY_FORWARD_KEY=test-only-gateway-key",
        "EUREKA_URL=http://localhost:8761/eureka/",
        "eureka.client.enabled=false"
})
@ActiveProfiles("dev")
class riderAdminApiApplicationTests {

    @Test
    void contextLoads() {
    }
}
