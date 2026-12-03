package com.rider.pricingservice.controller;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Full-stack (H2 + Flyway + real filters) tests for the service-authenticated internal
 * admin fare-config API consumed by Rider_AdminAPI.
 */
@SpringBootTest
@AutoConfigureMockMvc
class InternalAdminFareConfigControllerTest {

    private static final String BASE = "/api/v1/internal/admin/fare-configs";
    private static final String TOKEN_HEADER = "X-Rider-Service-Token";
    private static final String TOKEN = "test-service-token"; // src/test/resources/application.properties

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private JdbcTemplate jdbcTemplate;

    @BeforeEach
    void cleanTables() {
        jdbcTemplate.update("DELETE FROM fare_config_vehicle_rates");
        jdbcTemplate.update("DELETE FROM fare_configs");
    }

    private MockHttpServletRequestBuilder authed(MockHttpServletRequestBuilder builder) {
        return builder.header(TOKEN_HEADER, TOKEN);
    }

    private static String body(double bikeBaseFare, String createdBy) {
        return """
                {
                  "vehicleRates": {
                    "BIKE": {"baseFare": %s, "perKmRate": 8, "perMinuteRate": 1, "minimumFare": 30,
                             "nightChargePct": 10, "waitingChargePerMin": 1},
                    "Cab Economy": {"baseFare": 50, "perKmRate": 12, "perMinuteRate": 2, "minimumFare": 80,
                                    "nightChargePct": 20, "waitingChargePerMin": 2}
                  },
                  "surgeSettings": {"maxSurgeMultiplier": 2.5, "triggerDriverCountBelow": 3, "triggerRideRequestsAbove": 10},
                  "active": false,
                  "createdBy": %s
                }
                """.formatted(bikeBaseFare, createdBy == null ? "null" : "\"" + createdBy + "\"");
    }

    private JsonNode create(double bikeBaseFare, String createdBy) throws Exception {
        String json = mockMvc.perform(authed(post(BASE)).contentType(MediaType.APPLICATION_JSON)
                        .content(body(bikeBaseFare, createdBy)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(json);
    }

    @Test
    void activeReturns404WhenNoneActive() throws Exception {
        mockMvc.perform(authed(get(BASE + "/active")))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(false))
                .andExpect(jsonPath("$.errorMsg").value("No active fare config"));
    }

    @Test
    void createReturnsRawResponseAndActiveFindsIt() throws Exception {
        JsonNode created = create(20, "admin@rider.com");
        assertThat(created.has("status")).as("raw, not wrapped in ResponseObject").isFalse();
        assertThat(created.get("active").asBoolean()).isTrue(); // request's active=false is ignored
        assertThat(created.get("createdBy").asText()).isEqualTo("admin@rider.com");
        assertThat(created.get("effectiveFrom").isTextual()).isTrue();
        // Keys normalized to VehicleType enum names.
        assertThat(created.get("vehicleRates").has("BIKE")).isTrue();
        assertThat(created.get("vehicleRates").has("CAB_ECONOMY")).isTrue();

        mockMvc.perform(authed(get(BASE + "/active")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(created.get("id").asText()))
                .andExpect(jsonPath("$.active").value(true))
                .andExpect(jsonPath("$.createdBy").value("admin@rider.com"))
                .andExpect(jsonPath("$.vehicleRates.BIKE.baseFare.value").value(20.0))
                .andExpect(jsonPath("$.vehicleRates.BIKE.baseFare.code").value("INR"))
                .andExpect(jsonPath("$.vehicleRates.CAB_ECONOMY.perKmRate").value(12.0))
                .andExpect(jsonPath("$.surgeSettings.maxSurgeMultiplier").value(2.5))
                .andExpect(jsonPath("$.surgeSettings.triggerDriverCountBelow").value(3))
                .andExpect(jsonPath("$.surgeSettings.triggerRideRequestsAbove").value(10));
    }

    @Test
    void createMakesOnlyTheNewConfigActive() throws Exception {
        create(10, null);
        create(20, null);
        JsonNode third = create(30, "ops");

        Integer activeCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM fare_configs WHERE active = TRUE", Integer.class);
        assertThat(activeCount).isEqualTo(1);

        mockMvc.perform(authed(get(BASE + "/active")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(third.get("id").asText()))
                .andExpect(jsonPath("$.vehicleRates.BIKE.baseFare.value").value(30.0));
    }

    @Test
    void historyIsNewestFirst() throws Exception {
        JsonNode first = create(10, "a");
        Thread.sleep(5);
        JsonNode second = create(20, "b");
        Thread.sleep(5);
        JsonNode third = create(30, null);

        mockMvc.perform(authed(get(BASE)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(3))
                .andExpect(jsonPath("$[0].id").value(third.get("id").asText()))
                .andExpect(jsonPath("$[0].active").value(true))
                .andExpect(jsonPath("$[1].id").value(second.get("id").asText()))
                .andExpect(jsonPath("$[1].active").value(false))
                .andExpect(jsonPath("$[1].createdBy").value("b"))
                .andExpect(jsonPath("$[2].id").value(first.get("id").asText()))
                .andExpect(jsonPath("$[2].active").value(false));
    }

    @Test
    void negativeRateIsRejectedWith400AndNothingChanges() throws Exception {
        JsonNode existing = create(10, null);

        mockMvc.perform(authed(post(BASE)).contentType(MediaType.APPLICATION_JSON).content(body(-1, null)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(false))
                .andExpect(jsonPath("$.errorMsg").value("vehicleRates.BIKE.baseFare: must be a non-negative number"));

        mockMvc.perform(authed(get(BASE + "/active")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(existing.get("id").asText()));
    }

    @Test
    void negativeSurgeEmptyRatesAndUnknownVehicleTypeAreRejected() throws Exception {
        mockMvc.perform(authed(post(BASE)).contentType(MediaType.APPLICATION_JSON).content("""
                        {"vehicleRates": {"BIKE": {"baseFare": 1}},
                         "surgeSettings": {"maxSurgeMultiplier": -2}}
                        """))
                .andExpect(status().isBadRequest());
        mockMvc.perform(authed(post(BASE)).contentType(MediaType.APPLICATION_JSON).content("{\"vehicleRates\": {}}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(authed(post(BASE)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"vehicleRates\": {\"not a code!\": {\"baseFare\": 1}}}"))
                .andExpect(status().isBadRequest());
        Integer count = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM fare_configs", Integer.class);
        assertThat(count).isZero();
    }

    @Test
    void missingOrWrongServiceTokenIsRejectedWith401() throws Exception {
        mockMvc.perform(get(BASE + "/active"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(false));
        mockMvc.perform(get(BASE).header(TOKEN_HEADER, "wrong"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post(BASE).header(TOKEN_HEADER, "wrong").contentType(MediaType.APPLICATION_JSON)
                        .content(body(10, null)))
                .andExpect(status().isUnauthorized());
        // A user bearer token is not a substitute for the service token.
        mockMvc.perform(get(BASE).header("Authorization", "Bearer whatever"))
                .andExpect(status().isUnauthorized());
        Integer count = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM fare_configs", Integer.class);
        assertThat(count).isZero();
    }

    @Test
    void jwtProtectedEndpointsStillRequireJwt() throws Exception {
        // The service token must not open the JWT-protected API.
        mockMvc.perform(get("/api/v1/pricing/fare-configs").header(TOKEN_HEADER, TOKEN))
                .andExpect(status().isUnauthorized());
    }
}
