package com.rider.customerservice;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

@SpringBootTest
@ActiveProfiles("test")
class CustomerServiceApplicationTests {

    @Test
    void contextLoads() {
        // Verifies the full Spring context (security, JPA, Flyway-disabled H2) wires up
        // without errors.
    }
}
