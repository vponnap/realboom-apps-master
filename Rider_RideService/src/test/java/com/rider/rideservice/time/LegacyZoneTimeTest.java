package com.rider.rideservice.time;

import org.junit.jupiter.api.Test;

import java.time.DateTimeException;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class LegacyZoneTimeTest {

    private static final ZoneId KOLKATA = ZoneId.of("Asia/Kolkata");
    private static final ZoneId TOKYO = ZoneId.of("Asia/Tokyo");

    @Test
    void now_isTheInstantInTheLegacyZone() {
        Instant instant = Instant.parse("2030-01-01T10:00:00Z");

        assertThat(LegacyZoneTime.now(instant, KOLKATA)).isEqualTo(LocalDateTime.of(2030, 1, 1, 15, 30));
        assertThat(LegacyZoneTime.now(instant, TOKYO)).isEqualTo(LocalDateTime.of(2030, 1, 1, 19, 0));
    }

    @Test
    void parseDateTime_zoneLessIsKeptAsWritten() {
        assertThat(LegacyZoneTime.parseDateTime("2030-01-01T10:00:00", KOLKATA))
                .isEqualTo(LocalDateTime.of(2030, 1, 1, 10, 0));
        assertThat(LegacyZoneTime.parseDateTime("2030-01-01T10:00:00.123456", TOKYO))
                .isEqualTo(LocalDateTime.of(2030, 1, 1, 10, 0, 0, 123_456_000));
    }

    @Test
    void parseDateTime_zAndOffsetAreConvertedToTheLegacyZone() {
        assertThat(LegacyZoneTime.parseDateTime("2030-01-01T10:00:00Z", KOLKATA))
                .isEqualTo(LocalDateTime.of(2030, 1, 1, 15, 30));
        assertThat(LegacyZoneTime.parseDateTime("2030-01-01T10:00:00+05:30", KOLKATA))
                .isEqualTo(LocalDateTime.of(2030, 1, 1, 10, 0));
        assertThat(LegacyZoneTime.parseDateTime("2030-01-01T10:00:00-05:00", KOLKATA))
                .isEqualTo(LocalDateTime.of(2030, 1, 1, 20, 30));
        assertThat(LegacyZoneTime.parseDateTime("2030-01-01T10:00:00+05:30", TOKYO))
                .isEqualTo(LocalDateTime.of(2030, 1, 1, 13, 30));
    }

    @Test
    void parseDateTime_rejectsGarbage() {
        assertThatThrownBy(() -> LegacyZoneTime.parseDateTime("tomorrow", KOLKATA))
                .isInstanceOf(DateTimeException.class);
    }

    @Test
    void windowBound_dateOnlyIsTheWholeLegacyDay() {
        assertThat(LegacyZoneTime.windowBound("2030-01-01", false, KOLKATA))
                .isEqualTo(LocalDateTime.of(2030, 1, 1, 0, 0));
        assertThat(LegacyZoneTime.windowBound("2030-01-01", true, KOLKATA))
                .isEqualTo(LocalDateTime.of(2030, 1, 1, 23, 59, 59, 999_999_000));
    }

    @Test
    void windowBound_instantAndOffsetMoveToTheLegacyZone() {
        assertThat(LegacyZoneTime.windowBound("2030-01-01T00:00:00Z", false, KOLKATA))
                .isEqualTo(LocalDateTime.of(2030, 1, 1, 5, 30));
        assertThat(LegacyZoneTime.windowBound("2030-01-01T00:00:00+05:30", true, KOLKATA))
                .isEqualTo(LocalDateTime.of(2030, 1, 1, 0, 0));
        assertThat(LegacyZoneTime.windowBound("2030-01-01T00:00:00Z", false, TOKYO))
                .isEqualTo(LocalDateTime.of(2030, 1, 1, 9, 0));
    }

    @Test
    void windowBound_zoneLessStaysAsWritten() {
        assertThat(LegacyZoneTime.windowBound("2030-01-01T08:15:00", true, KOLKATA))
                .isEqualTo(LocalDateTime.of(2030, 1, 1, 8, 15));
    }

    @Test
    void windowBound_rejectsGarbageAndBadDates() {
        assertThatThrownBy(() -> LegacyZoneTime.windowBound("nope", false, KOLKATA))
                .isInstanceOf(DateTimeException.class);
        assertThatThrownBy(() -> LegacyZoneTime.windowBound("2030-13-45", false, KOLKATA))
                .isInstanceOf(DateTimeException.class);
    }
}
