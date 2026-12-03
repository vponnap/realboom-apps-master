package com.railcab.franchise.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;

import org.junit.jupiter.api.Test;

/** "Today" is a day in the business zone (India by default), not a UTC day: the five and a half hours after local midnight are the new day. */
class ClockConfigTest {

    @Test
    void theDefaultBusinessZoneIsIndia() {
        assertThat(new ClockConfig().clock(ClockConfig.DEFAULT_BUSINESS_ZONE).getZone()).isEqualTo(ZoneId.of("Asia/Kolkata"));
        assertThat(ClockConfig.businessClock(null).getZone()).isEqualTo(ZoneId.of("Asia/Kolkata"));
        assertThat(ClockConfig.businessClock("  ").getZone()).isEqualTo(ZoneId.of("Asia/Kolkata"));
    }

    @Test
    void aConfiguredZoneIsUsedAndTrimmed() {
        assertThat(ClockConfig.businessClock(" Asia/Dubai ").getZone()).isEqualTo(ZoneId.of("Asia/Dubai"));
        assertThat(ClockConfig.businessClock("UTC").getZone()).isEqualTo(ZoneId.of("UTC"));
    }

    @Test
    void aZoneThatDoesNotExistStopsTheServiceAtStartUp() {
        assertThatThrownBy(() -> ClockConfig.businessClock("Mars/Base"))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("franchise.business-zone").hasMessageContaining("Mars/Base");
    }

    @Test
    void justAfterLocalMidnightTheDayIsAlreadyTheNewOneAlthoughUtcIsStillOnTheOldDay() {
        Clock india = fixedAt("2026-11-06T19:00:00Z", ClockConfig.businessClock("Asia/Kolkata"));

        // 00:30 on 7 November in India is still 6 November in UTC.
        assertThat(LocalDate.now(india)).isEqualTo(LocalDate.parse("2026-11-07"));
        assertThat(LocalDate.now(fixedAt("2026-11-06T19:00:00Z", ClockConfig.businessClock("UTC")))).isEqualTo(LocalDate.parse("2026-11-06"));
    }

    @Test
    void theBoundariesOfTheFiveAndAHalfHourWindow() {
        ZoneId zone = ZoneId.of("Asia/Kolkata");
        // 18:29:59Z is 23:59:59 IST (still the 6th); 18:30:00Z is 00:00:00 IST on the 7th.
        assertThat(LocalDate.now(Clock.fixed(Instant.parse("2026-11-06T18:29:59Z"), zone))).isEqualTo(LocalDate.parse("2026-11-06"));
        assertThat(LocalDate.now(Clock.fixed(Instant.parse("2026-11-06T18:30:00Z"), zone))).isEqualTo(LocalDate.parse("2026-11-07"));
        // From 05:30 IST the two reckonings agree again.
        assertThat(LocalDate.now(Clock.fixed(Instant.parse("2026-11-07T00:00:00Z"), zone)))
                .isEqualTo(LocalDate.now(Clock.fixed(Instant.parse("2026-11-07T00:00:00Z"), ZoneId.of("UTC"))));
    }

    @Test
    void theMomentThatIsStoredDoesNotDependOnTheZone() {
        Instant moment = Instant.parse("2026-11-06T19:00:00Z");

        assertThat(Clock.fixed(moment, ZoneId.of("Asia/Kolkata")).instant()).isEqualTo(Clock.fixed(moment, ZoneId.of("UTC")).instant());
    }

    private static Clock fixedAt(String instant, Clock zoneSource) {
        return Clock.fixed(Instant.parse(instant), zoneSource.getZone());
    }
}
