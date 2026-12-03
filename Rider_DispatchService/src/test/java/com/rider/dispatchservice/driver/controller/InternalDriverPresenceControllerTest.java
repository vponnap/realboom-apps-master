package com.rider.dispatchservice.driver.controller;

import com.rider.dispatchservice.driver.model.DriverEntity;
import com.rider.dispatchservice.driver.model.DriverStatus;
import com.rider.dispatchservice.driver.repository.DriverRepository;
import com.rider.dispatchservice.driver.service.DriverCacheService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** The stale-driver endpoint used by the Location service's heartbeat sweeper. */
@SpringBootTest(properties = {
        "rider.internal.service-token=" + InternalDriverPresenceControllerTest.TOKEN,
        "rider.outbox.enabled=false",
        "rider.dispatch.offer-sweep-initial-delay-ms=3600000"
})
@AutoConfigureMockMvc
class InternalDriverPresenceControllerTest {

    static final String TOKEN = "presence-service-token";
    private static final String HEADER = "X-Rider-Service-Token";

    @Autowired private MockMvc mockMvc;
    @Autowired private DriverRepository driverRepository;
    @Autowired private JdbcTemplate jdbc;
    @MockBean private DriverCacheService driverCacheService;

    @BeforeEach
    void clean() {
        jdbc.update("DELETE FROM driver_ride_request_events");
        jdbc.update("DELETE FROM drivers");
    }

    private void driver(String id, DriverStatus s) {
        driverRepository.save(DriverEntity.builder().id(id).status(s).isDriverOnline(true).build());
    }

    @Test
    void availableDriverIsMarkedOffline() throws Exception {
        driver("a", DriverStatus.AVAILABLE);

        mockMvc.perform(post("/api/v1/internal/drivers/a/stale-offline").header(HEADER, TOKEN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.outcome").value("MARKED_OFFLINE"));

        DriverEntity after = driverRepository.findById("a").orElseThrow();
        assertThat(after.getStatus()).isEqualTo(DriverStatus.OFFLINE);
        assertThat(after.getIsDriverOnline()).isFalse();
    }

    @Test
    void busyOnTripAndOfferedDriversAreNeverTouched() throws Exception {
        driver("b", DriverStatus.BUSY);
        driver("t", DriverStatus.ON_TRIP);
        driver("o", DriverStatus.OFFERED);

        for (String id : new String[]{"b", "t", "o"}) {
            mockMvc.perform(post("/api/v1/internal/drivers/" + id + "/stale-offline").header(HEADER, TOKEN))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.outcome").value("ACTIVE"));
        }

        assertThat(driverRepository.findById("b").orElseThrow().getStatus()).isEqualTo(DriverStatus.BUSY);
        assertThat(driverRepository.findById("t").orElseThrow().getStatus()).isEqualTo(DriverStatus.ON_TRIP);
        assertThat(driverRepository.findById("o").orElseThrow().getStatus()).isEqualTo(DriverStatus.OFFERED);
    }

    @Test
    void offlineAndUnknownDriversReportAccordingly() throws Exception {
        driver("x", DriverStatus.OFFLINE);

        mockMvc.perform(post("/api/v1/internal/drivers/x/stale-offline").header(HEADER, TOKEN))
                .andExpect(jsonPath("$.outcome").value("ALREADY_OFFLINE"));
        mockMvc.perform(post("/api/v1/internal/drivers/nobody/stale-offline").header(HEADER, TOKEN))
                .andExpect(jsonPath("$.outcome").value("UNKNOWN"));
    }

    @Test
    void endpointRequiresTheServiceToken() throws Exception {
        driver("a", DriverStatus.AVAILABLE);

        mockMvc.perform(post("/api/v1/internal/drivers/a/stale-offline"))
                .andExpect(status().is4xxClientError());
        mockMvc.perform(post("/api/v1/internal/drivers/a/stale-offline").header(HEADER, "wrong"))
                .andExpect(status().is4xxClientError());

        assertThat(driverRepository.findById("a").orElseThrow().getStatus()).isEqualTo(DriverStatus.AVAILABLE);
    }
}
