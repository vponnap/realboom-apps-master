package com.rider.rideservice.controller;

import com.rider.rideservice.client.NmsServiceClient;
import com.rider.rideservice.entity.RideRequestEntity;
import com.rider.rideservice.events.EventBusPublisher;
import com.rider.rideservice.model.RideStatus;
import com.rider.rideservice.repository.RideRequestRepository;
import com.rider.rideservice.service.RideLockService;
import com.rider.rideservice.websocket.RideEventPublisher;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.time.LocalDateTime;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * The admin from/to window is applied to createdAt, which is zone-less wall-clock in the legacy zone
 * (Asia/Kolkata): instants and offsets are converted to it, a date means the whole legacy-zone day,
 * zone-less input stays as written. Rides sit exactly on and around the 2030-01-01 IST day edges.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class InternalAdminRideWindowTest {

    private static final String TOKEN = "test-service-token";
    private static final String URL = "/api/v1/internal/admin/rides";
    private static final String CUSTOMER = "cust-window";

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> "jdbc:h2:mem:rideservice-window;MODE=PostgreSQL;DB_CLOSE_DELAY=-1");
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
    @Autowired private RideRequestRepository repository;
    @Autowired private org.springframework.jdbc.core.JdbcTemplate jdbc;

    @MockBean private RideLockService rideLockService;
    @MockBean private RideEventPublisher rideEventPublisher;
    @MockBean private NmsServiceClient nmsServiceClient;
    @MockBean private EventBusPublisher eventBusPublisher;

    @BeforeEach
    void seed() {
        jdbc.update("DELETE FROM ride_requests");
        // IST wall-clock createdAt values around the start (00:00) and end (23:59:59) of 2030-01-01 IST
        ride("before-day", LocalDateTime.of(2029, 12, 31, 23, 59, 59));
        ride("day-start", LocalDateTime.of(2030, 1, 1, 0, 0, 0));
        ride("morning-0530", LocalDateTime.of(2030, 1, 1, 5, 30, 0));
        ride("day-end", LocalDateTime.of(2030, 1, 1, 23, 59, 59));
        ride("after-day", LocalDateTime.of(2030, 1, 2, 0, 0, 0));
    }

    private void ride(String id, LocalDateTime createdAt) {
        repository.save(RideRequestEntity.builder().id(id).customerId(CUSTOMER).vehicleType("BIKE")
                .status(RideStatus.CLOSED).createdAt(createdAt).build());
    }

    private ResultActions window(String from, String to) throws Exception {
        var request = get(URL).header("X-Rider-Service-Token", TOKEN).queryParam("customerId", CUSTOMER);
        if (from != null) request.queryParam("from", from);
        if (to != null) request.queryParam("to", to);
        return mockMvc.perform(request);
    }

    @Test
    void instant_isConvertedToTheLegacyZone() throws Exception {
        // 2029-12-31T18:30:00Z = 2030-01-01T00:00 IST ... 2030-01-01T18:29:59Z = 23:59:59 IST
        window("2029-12-31T18:30:00Z", "2030-01-01T18:29:59Z").andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(3))
                .andExpect(jsonPath("$.content[?(@.id=='before-day')]").isEmpty())
                .andExpect(jsonPath("$.content[?(@.id=='day-start')]").isNotEmpty())
                .andExpect(jsonPath("$.content[?(@.id=='day-end')]").isNotEmpty())
                .andExpect(jsonPath("$.content[?(@.id=='after-day')]").isEmpty());
    }

    @Test
    void midnightUtc_nowStartsAt0530Ist_notAtMidnightIst() throws Exception {
        // the old UTC conversion compared createdAt with 00:00 and so included day-start; the correct bound is 05:30
        window("2030-01-01T00:00:00Z", null).andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(3))
                .andExpect(jsonPath("$.content[?(@.id=='day-start')]").isEmpty())
                .andExpect(jsonPath("$.content[?(@.id=='morning-0530')]").isNotEmpty());
    }

    @Test
    void offset_isConvertedToTheLegacyZone() throws Exception {
        window("2030-01-01T00:00:00+05:30", "2030-01-01T23:59:59+05:30").andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(3));
        // +00:00 is exactly 05:30 IST (the morning-0530 ride)
        window("2030-01-01T00:00:00+00:00", "2030-01-01T00:00:00+00:00").andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1));
    }

    @Test
    void dateOnly_isTheWholeLegacyDay() throws Exception {
        window("2030-01-01", "2030-01-01").andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(3))
                .andExpect(jsonPath("$.content[?(@.id=='before-day')]").isEmpty())
                .andExpect(jsonPath("$.content[?(@.id=='after-day')]").isEmpty());
    }

    @Test
    void zoneLess_staysAsWritten() throws Exception {
        window("2030-01-01T05:30:00", "2030-01-01T05:30:00").andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].id").value("morning-0530"));
    }

    @Test
    void noBounds_returnsEverything_andGarbageIs400() throws Exception {
        window(null, null).andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(5));
        window("yesterday", null).andExpect(status().isBadRequest());
        window(null, "2030-13-45").andExpect(status().isBadRequest());
    }
}
