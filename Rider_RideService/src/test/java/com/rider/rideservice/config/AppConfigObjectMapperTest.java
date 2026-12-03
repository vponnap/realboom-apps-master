package com.rider.rideservice.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** Dates must go out as ISO text: Admin, DriverEarnings and the mobile apps cannot read the numeric-array form. */
class AppConfigObjectMapperTest {

    @Test
    void serialisesLocalDateTimeAsIsoText() throws Exception {
        ObjectMapper mapper = new AppConfig().objectMapper(com.rider.rideservice.time.RideTimeProperties.defaults());

        String json = mapper.writeValueAsString(Map.of("createdAt", LocalDateTime.of(2026, 10, 10, 22, 11, 13)));

        assertThat(json).isEqualTo("{\"createdAt\":\"2026-10-10T22:11:13\"}");
    }
}
