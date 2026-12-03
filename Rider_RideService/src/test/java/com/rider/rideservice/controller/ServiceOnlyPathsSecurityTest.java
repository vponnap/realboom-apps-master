package com.rider.rideservice.controller;

import com.rider.rideservice.client.NmsServiceClient;
import com.rider.rideservice.events.EventBusPublisher;
import com.rider.rideservice.security.JwtService;
import com.rider.rideservice.service.RideLockService;
import com.rider.rideservice.websocket.RideEventPublisher;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * The backend-only paths (driver assignment, payment result, internal admin API) have no role check: they are
 * served by a chain where only the service credential can authenticate. This proves an end-user token, even a
 * valid one, never reaches them, while the service token still does.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ServiceOnlyPathsSecurityTest {

    private static final String TOKEN = "test-service-token";
    private static final String HEADER = "X-Rider-Service-Token";

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> "jdbc:h2:mem:rideservice-svconly;MODE=PostgreSQL;DB_CLOSE_DELAY=-1");
        registry.add("spring.datasource.driver-class-name", () -> "org.h2.Driver");
        registry.add("spring.jpa.hibernate.ddl-auto", () -> "create-drop");
        registry.add("spring.jpa.database-platform", () -> "org.hibernate.dialect.H2Dialect");
        registry.add("spring.flyway.enabled", () -> "false");
        registry.add("spring.data.redis.host", () -> "localhost");
        registry.add("rider.websocket-relay.enabled", () -> "false");
        registry.add("rider.outbox.enabled", () -> "false");
        registry.add("rider.internal.service-token", () -> TOKEN);
    }

    @Autowired private MockMvc mockMvc;
    @Autowired private JwtService jwtService;

    @MockBean private RideLockService rideLockService;
    @MockBean private RideEventPublisher rideEventPublisher;
    @MockBean private NmsServiceClient nmsServiceClient;
    @MockBean private EventBusPublisher eventBusPublisher;

    private String userToken() {
        return "Bearer " + jwtService.generateToken("user-1", "CUSTOMER");
    }

    @Test
    void aUserTokenCannotReachTheServiceOnlyPaths() throws Exception {
        mockMvc.perform(post("/api/v1/ride/rides/r1/assign-driver").header("Authorization", userToken())
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/v1/ride/rides/r1/payment-result").header("Authorization", userToken())
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/internal/admin/rides/r1").header("Authorization", userToken()))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void noCredentialAtAllIsRefused() throws Exception {
        mockMvc.perform(post("/api/v1/ride/rides/r1/assign-driver").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isUnauthorized());
    }

    /** The public trip-tracking read needs no login (the share token is checked by the service), for GET only. */
    @Test
    void thePublicTrackPath_isOpenForGetOnly() throws Exception {
        mockMvc.perform(get("/api/v1/ride/public/track").header("X-Share-Token", "unknown-token"))
                .andExpect(status().isNotFound())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.header()
                        .string("Cache-Control", "no-store"));
        mockMvc.perform(get("/api/v1/ride/public/track")).andExpect(status().isNotFound());
        mockMvc.perform(post("/api/v1/ride/public/track").header("X-Share-Token", "unknown-token"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .delete("/api/v1/ride/public/track")).andExpect(status().isUnauthorized());
        // the share-link management endpoints still need a login
        mockMvc.perform(post("/api/v1/ride/rides/r1/share-links")).andExpect(status().isUnauthorized());
    }

    @Test
    void theServiceTokenPassesSecurityAndReachesTheController() throws Exception {
        // The ride does not exist, so the controller answers a business error, never 401/403.
        int code = mockMvc.perform(get("/api/v1/internal/admin/rides/missing").header(HEADER, TOKEN))
                .andReturn().getResponse().getStatus();
        org.junit.jupiter.api.Assertions.assertTrue(code != 401 && code != 403, "service token was refused: " + code);
    }
}
