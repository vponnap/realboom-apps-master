package com.rider.dispatchservice.driver.controller;

import com.rider.dispatchservice.driver.model.DriverEntity;
import com.rider.dispatchservice.driver.model.DriverRideRequestEventEntity;
import com.rider.dispatchservice.driver.model.DriverStatus;
import com.rider.dispatchservice.driver.model.RideRequestEventType;
import com.rider.dispatchservice.driver.repository.DriverRepository;
import com.rider.dispatchservice.driver.repository.DriverRideRequestEventRepository;
import com.rider.dispatchservice.driver.service.DriverCacheService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDateTime;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.hasSize;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Full-stack (security filter chain + controller + service + JPA on H2) tests for the
 * Rider_AdminAPI internal endpoints under /api/v1/internal/admin. The Redis-backed
 * DriverCacheService is mocked, since no Redis runs during tests.
 */
@SpringBootTest(properties = "rider.internal.service-token=" + InternalAdminDriverControllerTest.TOKEN)
@AutoConfigureMockMvc
class InternalAdminDriverControllerTest {

    static final String TOKEN = "test-service-token";
    private static final String HEADER = "X-Rider-Service-Token";

    @Autowired private MockMvc mockMvc;
    @Autowired private DriverRepository driverRepository;
    @Autowired private DriverRideRequestEventRepository eventRepository;
    @Autowired private JdbcTemplate jdbcTemplate;
    @MockBean private DriverCacheService driverCacheService;

    @BeforeEach
    void cleanTables() {
        jdbcTemplate.update("DELETE FROM driver_ride_request_events");
        jdbcTemplate.update("DELETE FROM driver_fcm_tokens");
        jdbcTemplate.update("DELETE FROM drivers");
    }

    private DriverEntity driver(String id, String phone, DriverStatus status) {
        return driverRepository.save(DriverEntity.builder()
                .id(id).name("Driver " + id).phoneNumber(phone).status(status)
                .isDriverOnline(status == DriverStatus.AVAILABLE)
                .vehicleType("Auto")
                .createdAt(LocalDateTime.now()).updatedAt(LocalDateTime.now())
                .build());
    }

    private void event(String driverId, RideRequestEventType type) {
        eventRepository.save(DriverRideRequestEventEntity.builder()
                .id(UUID.randomUUID().toString()).driverId(driverId).rideId("ride-" + UUID.randomUUID())
                .eventType(type).createdAt(LocalDateTime.now()).build());
    }

    // ---- auth ----

    @Test
    void missingTokenIsRejected() throws Exception {
        driver("d1", "9876543210", DriverStatus.OFFLINE);
        mockMvc.perform(get("/api/v1/internal/admin/drivers/by-phone").param("phone", "9876543210"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(put("/api/v1/internal/admin/drivers/by-phone")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"phoneNumber\":\"9876543210\",\"active\":false}"))
                .andExpect(status().isUnauthorized());
        assertThat(driverRepository.findById("d1").orElseThrow().getStatus()).isEqualTo(DriverStatus.OFFLINE);
    }

    @Test
    void invalidTokenIsRejected() throws Exception {
        mockMvc.perform(get("/api/v1/internal/admin/driver-events/summary").param("driverIds", "d1")
                        .header(HEADER, "wrong-token"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void existingPublicDriverRoutesStayOpen() throws Exception {
        // /api/v1/dispatch/drivers/** is still permitAll (no token) — 404 comes from the controller, not security.
        mockMvc.perform(get("/api/v1/dispatch/drivers/nope")).andExpect(status().isNotFound());
    }

    // ---- by-phone ----

    @Test
    void getByPhoneMatchesAcrossFormatsAndReturnsRawDriverJson() throws Exception {
        driver("d1", "+919876543210", DriverStatus.AVAILABLE);

        for (String input : new String[]{"9876543210", "+91 98765 43210", "09876543210", "919876543210"}) {
            mockMvc.perform(get("/api/v1/internal/admin/drivers/by-phone").param("phone", input).header(HEADER, TOKEN))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.id").value("d1"))
                    .andExpect(jsonPath("$.phoneNumber").value("+919876543210"))
                    .andExpect(jsonPath("$.status").value("AVAILABLE"))
                    .andExpect(jsonPath("$.isDriverOnline").value(true))
                    .andExpect(jsonPath("$.vehicleType").value("Auto"));
        }
    }

    @Test
    void getByPhonePrefersExactStoredSpelling() throws Exception {
        driver("plain", "9876543210", DriverStatus.OFFLINE);
        driver("intl", "+919876543210", DriverStatus.OFFLINE);
        mockMvc.perform(get("/api/v1/internal/admin/drivers/by-phone").param("phone", "+919876543210").header(HEADER, TOKEN))
                .andExpect(jsonPath("$.id").value("intl"));
        mockMvc.perform(get("/api/v1/internal/admin/drivers/by-phone").param("phone", "09876543210").header(HEADER, TOKEN))
                .andExpect(jsonPath("$.id").value("plain"));
    }

    @Test
    void getByPhoneReturns404WhenMissingAnd400WithoutParam() throws Exception {
        mockMvc.perform(get("/api/v1/internal/admin/drivers/by-phone").param("phone", "9000000000").header(HEADER, TOKEN))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(false));
        mockMvc.perform(get("/api/v1/internal/admin/drivers/by-phone").header(HEADER, TOKEN))
                .andExpect(status().isBadRequest());
    }

    // ---- bulk ----

    @Test
    void bulkLookupByPhonesAndIds() throws Exception {
        driver("d1", "9876543210", DriverStatus.OFFLINE);
        driver("d2", "+919123456789", DriverStatus.OFFLINE);
        driver("d3", "9000000003", DriverStatus.OFFLINE);
        driver("d4", "9000000004", DriverStatus.OFFLINE);

        mockMvc.perform(get("/api/v1/internal/admin/drivers")
                        .param("phones", "+919876543210,9123456789,9999999999")
                        .param("ids", "d3,d1,missing")
                        .header(HEADER, TOKEN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(3)))
                .andExpect(jsonPath("$[*].id", containsInAnyOrder("d1", "d2", "d3")));

        mockMvc.perform(get("/api/v1/internal/admin/drivers").header(HEADER, TOKEN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(0)));
    }

    @Test
    void bulkLookupRejectsMoreThan500Values() throws Exception {
        String phones = IntStream.range(0, 501).mapToObj(i -> String.valueOf(9000000000L + i))
                .collect(Collectors.joining(","));
        mockMvc.perform(get("/api/v1/internal/admin/drivers").param("phones", phones).header(HEADER, TOKEN))
                .andExpect(status().isBadRequest());
    }

    // ---- upsert ----

    @Test
    void upsertCreatesMissingDriver() throws Exception {
        mockMvc.perform(put("/api/v1/internal/admin/drivers/by-phone").header(HEADER, TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"phoneNumber":"9876543210","name":"Ravi","email":"ravi@example.com","city":"Hyderabad",
                                 "vehicleType":"CAB_ECONOMY","vehicleNumber":"TS09AB1234","vehicleModel":"Dzire","active":true}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").isNotEmpty())
                .andExpect(jsonPath("$.phoneNumber").value("+919876543210"))
                .andExpect(jsonPath("$.name").value("Ravi"))
                .andExpect(jsonPath("$.vehicleType").value("Cab Economy"))
                .andExpect(jsonPath("$.status").value("OFFLINE"))
                .andExpect(jsonPath("$.isDriverOnline").value(false));

        DriverEntity saved = driverRepository.findByPhoneNumber("+919876543210").orElseThrow();
        assertThat(saved.getOnlineHoursCount()).isEqualTo(0.0);
        assertThat(saved.getCity()).isEqualTo("Hyderabad");
        verify(driverCacheService).put(any(DriverEntity.class));
    }

    @Test
    void upsertAcceptsANumberOfAnotherCountryAndRejectsGarbage() throws Exception {
        mockMvc.perform(put("/api/v1/internal/admin/drivers/by-phone").header(HEADER, TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"phoneNumber\":\"+971 50 123 4567\",\"name\":\"Omar\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.phoneNumber").value("+971501234567"));

        mockMvc.perform(put("/api/v1/internal/admin/drivers/by-phone").header(HEADER, TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"phoneNumber\":\"not a phone\",\"name\":\"Bad\"}"))
                .andExpect(status().is4xxClientError());
    }

    @Test
    void upsertCreatesSuspendedDriverWhenInactive() throws Exception {
        mockMvc.perform(put("/api/v1/internal/admin/drivers/by-phone").header(HEADER, TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"phoneNumber\":\"9876543210\",\"active\":false}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUSPENDED"));
    }

    @Test
    void upsertUpdatesOnlyNonNullFieldsOfExistingDriver() throws Exception {
        DriverEntity existing = driver("d1", "+919876543210", DriverStatus.AVAILABLE);
        existing.setCity("Pune");
        existing.setVehicleModel("Ape");
        driverRepository.save(existing);

        mockMvc.perform(put("/api/v1/internal/admin/drivers/by-phone").header(HEADER, TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"phoneNumber\":\"9876543210\",\"name\":\"Renamed\",\"vehicleType\":\"Bike\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value("d1"))
                .andExpect(jsonPath("$.name").value("Renamed"))
                .andExpect(jsonPath("$.city").value("Pune"))
                .andExpect(jsonPath("$.vehicleModel").value("Ape"))
                .andExpect(jsonPath("$.vehicleType").value("Bike"))
                .andExpect(jsonPath("$.phoneNumber").value("+919876543210"))
                .andExpect(jsonPath("$.status").value("AVAILABLE"));
        assertThat(driverRepository.findById("d1").orElseThrow().getName()).isEqualTo("Renamed");
    }

    @Test
    void upsertSuspendsAndReactivates() throws Exception {
        driver("d1", "9876543210", DriverStatus.AVAILABLE);

        mockMvc.perform(put("/api/v1/internal/admin/drivers/by-phone").header(HEADER, TOKEN)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"phoneNumber\":\"9876543210\",\"active\":false}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUSPENDED"))
                .andExpect(jsonPath("$.isDriverOnline").value(false));
        DriverEntity suspended = driverRepository.findById("d1").orElseThrow();
        assertThat(suspended.getStatus()).isEqualTo(DriverStatus.SUSPENDED);
        assertThat(suspended.getIsDriverOnline()).isFalse();

        mockMvc.perform(put("/api/v1/internal/admin/drivers/by-phone").header(HEADER, TOKEN)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"phoneNumber\":\"9876543210\",\"active\":true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("OFFLINE"));

        // active=true on a non-suspended driver leaves status alone
        DriverEntity d = driverRepository.findById("d1").orElseThrow();
        d.setStatus(DriverStatus.ON_TRIP);
        driverRepository.save(d);
        mockMvc.perform(put("/api/v1/internal/admin/drivers/by-phone").header(HEADER, TOKEN)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"phoneNumber\":\"9876543210\",\"active\":true}"))
                .andExpect(jsonPath("$.status").value("ON_TRIP"));
    }

    @Test
    void upsertValidatesBody() throws Exception {
        mockMvc.perform(put("/api/v1/internal/admin/drivers/by-phone").header(HEADER, TOKEN)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"No phone\"}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(put("/api/v1/internal/admin/drivers/by-phone").header(HEADER, TOKEN)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"phoneNumber\":\"9876543210\",\"vehicleType\":\"not a code!\"}"))
                .andExpect(status().isBadRequest());
    }

    // ---- events summary ----

    @Test
    void eventSummaryCountsPerDriverIncludingZeroRows() throws Exception {
        event("d1", RideRequestEventType.OFFERED);
        event("d1", RideRequestEventType.OFFERED);
        event("d1", RideRequestEventType.OFFERED);
        event("d1", RideRequestEventType.ACCEPTED);
        event("d1", RideRequestEventType.DECLINED);
        event("d2", RideRequestEventType.OFFERED);
        event("d2", RideRequestEventType.EXPIRED);
        event("other", RideRequestEventType.OFFERED);

        mockMvc.perform(get("/api/v1/internal/admin/driver-events/summary").param("driverIds", "d1,d2,d3")
                        .header(HEADER, TOKEN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(3)))
                .andExpect(jsonPath("$[0].driverId").value("d1"))
                .andExpect(jsonPath("$[0].offered").value(3))
                .andExpect(jsonPath("$[0].accepted").value(1))
                .andExpect(jsonPath("$[0].declined").value(1))
                .andExpect(jsonPath("$[0].expired").value(0))
                .andExpect(jsonPath("$[1].driverId").value("d2"))
                .andExpect(jsonPath("$[1].offered").value(1))
                .andExpect(jsonPath("$[1].expired").value(1))
                .andExpect(jsonPath("$[2].driverId").value("d3"))
                .andExpect(jsonPath("$[2].offered").value(0))
                .andExpect(jsonPath("$[2].accepted").value(0))
                .andExpect(jsonPath("$[2].declined").value(0))
                .andExpect(jsonPath("$[2].expired").value(0));
    }
}
