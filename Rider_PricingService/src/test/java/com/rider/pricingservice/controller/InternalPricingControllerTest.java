package com.rider.pricingservice.controller;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * The internal pricing endpoints RideService calls: reachable with the service token and no user JWT,
 * refused without it, and the public path still demands a user JWT.
 */
@SpringBootTest
@AutoConfigureMockMvc
class InternalPricingControllerTest {

    private static final String TOKEN_HEADER = "X-Rider-Service-Token";
    private static final String TOKEN = "test-service-token"; // src/test/resources/application.properties
    private static final String ESTIMATE_BODY = """
            {"pickupLat":17.49,"pickupLng":78.39,"dropLat":17.52,"dropLng":78.32,
             "distanceKm":8.5,"durationMinutes":20,"vehicleType":"BIKE"}
            """;

    @Autowired private MockMvc mockMvc;

    @Test
    void internalEstimateWithoutServiceTokenIsRefused() throws Exception {
        mockMvc.perform(post("/api/v1/internal/pricing/estimate")
                        .contentType(MediaType.APPLICATION_JSON).content(ESTIMATE_BODY))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void internalEstimateWithServiceTokenIsNotAuthenticationRejected() throws Exception {
        int httpStatus = mockMvc.perform(post("/api/v1/internal/pricing/estimate")
                        .header(TOKEN_HEADER, TOKEN)
                        .contentType(MediaType.APPLICATION_JSON).content(ESTIMATE_BODY))
                .andReturn().getResponse().getStatus();
        // 200 with a fare, or a business error if no fare config is seeded in the test DB - never 401/403.
        org.assertj.core.api.Assertions.assertThat(httpStatus).isNotIn(401, 403);
    }

    @Test
    void waitingRateNeedsTheServiceToken() throws Exception {
        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .get("/api/v1/internal/pricing/waiting-rate").param("vehicleType", "BIKE"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void waitingRateWithServiceTokenAnswersFromTheFallbackRates() throws Exception {
        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .get("/api/v1/internal/pricing/waiting-rate")
                        .param("cityCode", "hyd").param("vehicleType", "BIKE")
                        .header(TOKEN_HEADER, TOKEN))
                .andExpect(status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers
                        .jsonPath("$.object.vehicleType").value("BIKE"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers
                        .jsonPath("$.object.waitingChargePerMin").exists());
    }

    @Test
    void waitingRateForAnUnknownVehicleTypeIsABadRequest() throws Exception {
        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .get("/api/v1/internal/pricing/waiting-rate").param("vehicleType", "NOT_A_TYPE_X")
                        .header(TOKEN_HEADER, TOKEN))
                .andExpect(status().isBadRequest());
    }

    @Test
    void publicEstimateStillRequiresAUserToken() throws Exception {
        mockMvc.perform(post("/api/v1/pricing/estimate")
                        .header(TOKEN_HEADER, TOKEN)
                        .contentType(MediaType.APPLICATION_JSON).content(ESTIMATE_BODY))
                .andExpect(status().isUnauthorized());
    }
}
