package com.rider.driverearningsservice;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

@SpringBootTest
@ActiveProfiles("test")
class DriverEarningsServiceApplicationTests {

    @Test
    void contextLoads() {
        // Verifies the full Spring context (security, JPA, Flyway-disabled H2) wires up
        // without errors.
    }
}
