package com.rider.rideservice.dto;

import com.fasterxml.jackson.databind.JsonMappingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.rider.rideservice.config.AppConfig;
import com.rider.rideservice.time.RideTimeProperties;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** What gets stored for each inbound scheduledAt form (Jackson 2.17 with the app's own mapper). */
class ScheduledAtInboundParsingTest {

    private final ObjectMapper kolkata = new AppConfig().objectMapper(RideTimeProperties.defaults());
    private final ObjectMapper newYork = new AppConfig().objectMapper(new RideTimeProperties("America/New_York"));

    private static String schedule(String scheduledAt) {
        return "{\"customerId\":\"c1\",\"pickupLat\":1.0,\"pickupLng\":2.0,\"dropLat\":3.0,\"dropLng\":4.0,"
                + "\"scheduledAt\":" + scheduledAt + "}";
    }

    private LocalDateTime scheduled(ObjectMapper mapper, String scheduledAt) throws Exception {
        return mapper.readValue(schedule(scheduledAt), ScheduleRideRequest.class).scheduledAt();
    }

    @Test
    void zoneLessIsStoredAsWritten() throws Exception {
        assertThat(scheduled(kolkata, "\"2030-01-01T10:00:00\"")).isEqualTo(LocalDateTime.of(2030, 1, 1, 10, 0));
        assertThat(scheduled(kolkata, "\"2030-01-01T10:00:00.123456\""))
                .isEqualTo(LocalDateTime.of(2030, 1, 1, 10, 0, 0, 123_456_000));
        // the Flutter app sends toIso8601String() of a local DateTime with microseconds and no offset
        assertThat(scheduled(newYork, "\"2030-01-01T10:00:00\"")).isEqualTo(LocalDateTime.of(2030, 1, 1, 10, 0));
    }

    @Test
    void trailingZIsConvertedToTheLegacyZone() throws Exception {
        assertThat(scheduled(kolkata, "\"2030-01-01T10:00:00Z\"")).isEqualTo(LocalDateTime.of(2030, 1, 1, 15, 30));
        assertThat(scheduled(newYork, "\"2030-01-01T10:00:00Z\"")).isEqualTo(LocalDateTime.of(2030, 1, 1, 5, 0));
    }

    @Test
    void explicitOffsetIsConvertedToTheLegacyZone() throws Exception {
        assertThat(scheduled(kolkata, "\"2030-01-01T10:00:00+05:30\"")).isEqualTo(LocalDateTime.of(2030, 1, 1, 10, 0));
        assertThat(scheduled(kolkata, "\"2030-01-01T10:00:00+00:00\"")).isEqualTo(LocalDateTime.of(2030, 1, 1, 15, 30));
        assertThat(scheduled(newYork, "\"2030-01-01T10:00:00+05:30\"")).isEqualTo(LocalDateTime.of(2029, 12, 31, 23, 30));
    }

    @Test
    void invalidValuesAreRejected() {
        assertThatThrownBy(() -> scheduled(kolkata, "\"tomorrow at 5\"")).isInstanceOf(JsonMappingException.class);
        assertThatThrownBy(() -> scheduled(kolkata, "\"2030-01-01T25:00:00\"")).isInstanceOf(JsonMappingException.class);
    }

    @Test
    void blankBecomesNullSoNotNullValidationRejectsIt() throws Exception {
        assertThat(scheduled(kolkata, "\"\"")).isNull();
        assertThat(scheduled(kolkata, "null")).isNull();
    }

    @Test
    void rescheduleRequestIsTolerantToo() throws Exception {
        RescheduleRideRequest zoned = kolkata.readValue(
                "{\"scheduledAt\":\"2030-01-01T10:00:00Z\",\"customerId\":\"c1\"}", RescheduleRideRequest.class);
        RescheduleRideRequest plain = kolkata.readValue(
                "{\"scheduledAt\":\"2030-01-01T10:00:00\"}", RescheduleRideRequest.class);

        assertThat(zoned.scheduledAt()).isEqualTo(LocalDateTime.of(2030, 1, 1, 15, 30));
        assertThat(plain.scheduledAt()).isEqualTo(LocalDateTime.of(2030, 1, 1, 10, 0));
    }

    @Test
    void outboundFormatIsUnchanged() throws Exception {
        String json = kolkata.writeValueAsString(
                new RescheduleRideRequest(LocalDateTime.of(2030, 1, 1, 10, 0), null));

        assertThat(json).contains("\"scheduledAt\":\"2030-01-01T10:00:00\"");
    }
}
