package com.rider.dispatchservice;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

/**
 * ddl-auto=create-drop + H2 (MODE=PostgreSQL) here instead of Flyway/Postgres, since
 * this is a plain context-loads smoke test and no live Postgres/Redis is required to
 * run it. Flyway/Postgres are exercised for real when running against docker-compose.
 */
@SpringBootTest
class DispatchServiceApplicationTests {

    @Test
    void contextLoads() {
    }
}
