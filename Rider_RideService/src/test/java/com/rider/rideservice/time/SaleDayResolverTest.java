package com.rider.rideservice.time;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/** A ride's sale day is the day it was booked in its organization's time zone (TIMEZONE_CONTRACT), else its wall-clock day. */
class SaleDayResolverTest {

    private static final ZoneId KOLKATA = ZoneId.of("Asia/Kolkata");
    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-11-09T20:00:00Z"), KOLKATA);
    private static final OrganizationZones ZONES = tenant -> Optional.ofNullable(Map.of(
            "org-in", ZoneId.of("Asia/Kolkata"), "org-ny", ZoneId.of("America/New_York")).get(tenant));

    private final SaleDayResolver resolver = SaleDayResolver.of(ZONES, KOLKATA, CLOCK);

    @Test
    void aRideBookedJustAfterMidnightInKolkataCountsOnThatDayForAnIndianOrganization() {
        // 00:15 in Kolkata on the 10th: the plan an Indian organization opened on the 10th covers it from its first minute.
        assertThat(resolver.saleDay("org-in", LocalDateTime.parse("2026-11-10T00:15:00"))).isEqualTo(LocalDate.parse("2026-11-10"));
    }

    @Test
    void theSameMomentIsStillThePreviousDayForAnOrganizationInNewYork() {
        assertThat(resolver.saleDay("org-ny", LocalDateTime.parse("2026-11-10T00:15:00"))).isEqualTo(LocalDate.parse("2026-11-09"));
    }

    @Test
    void withoutAKnownZoneTheWallClockDayIsUsedAsBefore() {
        assertThat(resolver.saleDay("org-unknown", LocalDateTime.parse("2026-11-10T00:15:00"))).isEqualTo(LocalDate.parse("2026-11-10"));
        assertThat(resolver.saleDay(null, LocalDateTime.parse("2026-11-10T00:15:00"))).isEqualTo(LocalDate.parse("2026-11-10"));
        assertThat(SaleDayResolver.wallClock(CLOCK).saleDay("org-ny", LocalDateTime.parse("2026-11-10T00:15:00")))
                .isEqualTo(LocalDate.parse("2026-11-10"));
    }

    @Test
    void aRideWithNoBookingTimeCountsOnTodayInItsOrganizationsZone() {
        // 20:00 UTC on the 9th is 01:30 on the 10th in Kolkata and 15:00 on the 9th in New York.
        assertThat(resolver.saleDay("org-in", null)).isEqualTo(LocalDate.parse("2026-11-10"));
        assertThat(resolver.saleDay("org-ny", null)).isEqualTo(LocalDate.parse("2026-11-09"));
        assertThat(resolver.saleDay("org-unknown", null)).isEqualTo(LocalDate.parse("2026-11-10"));
    }
}
