package com.rider.dispatchservice.security;

import com.rider.dispatchservice.driver.service.DriverCacheService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * /api/v1/internal/** has no role check: it is served by a chain where only the service credential can
 * authenticate. A valid end-user token must never reach it.
 */
@SpringBootTest(properties = {
        "rider.internal.service-token=" + InternalPathsSecurityTest.TOKEN,
        "rider.outbox.enabled=false",
        "rider.dispatch.offer-sweep-initial-delay-ms=3600000"
})
@AutoConfigureMockMvc
class InternalPathsSecurityTest {

    static final String TOKEN = "internal-paths-token";

    @Autowired private MockMvc mockMvc;
    @Autowired private JwtService jwtService;
    @MockBean private DriverCacheService driverCacheService;

    @Test
    void aUserTokenCannotCallAnInternalEndpoint() throws Exception {
        String bearer = "Bearer " + jwtService.generateToken("user-1", "DRIVER");
        mockMvc.perform(post("/api/v1/internal/drivers/a/stale-offline").header("Authorization", bearer))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void aWrongServiceTokenIsRefused() throws Exception {
        mockMvc.perform(post("/api/v1/internal/drivers/a/stale-offline").header("X-Rider-Service-Token", "nope"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void theServiceTokenIsAccepted() throws Exception {
        int code = mockMvc.perform(post("/api/v1/internal/drivers/a/stale-offline")
                        .header("X-Rider-Service-Token", TOKEN))
                .andReturn().getResponse().getStatus();
        org.junit.jupiter.api.Assertions.assertTrue(code != 401 && code != 403, "service token was refused: " + code);
    }
}
