package com.rider.rideservice.time;

import com.rider.rideservice.config.ClockConfig;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.ZoneId;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class RideTimePropertiesTest {

    @Test
    void defaultsToKolkata() {
        assertThat(new RideTimeProperties(null).zone()).isEqualTo(ZoneId.of("Asia/Kolkata"));
        assertThat(new RideTimeProperties("  ").zone()).isEqualTo(ZoneId.of("Asia/Kolkata"));
        assertThat(RideTimeProperties.defaults().legacyZone()).isEqualTo("Asia/Kolkata");
    }

    @Test
    void honoursAConfiguredZone() {
        assertThat(new RideTimeProperties("America/New_York").zone()).isEqualTo(ZoneId.of("America/New_York"));
    }

    @Test
    void rejectsAnUnknownZoneAtStartup() {
        assertThatThrownBy(() -> new RideTimeProperties("Mars/Olympus"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Mars/Olympus");
    }

    @Test
    void clockBeanIsPinnedToTheConfiguredZone() {
        Clock clock = new ClockConfig().clock(new RideTimeProperties("Asia/Tokyo"));

        assertThat(clock.getZone()).isEqualTo(ZoneId.of("Asia/Tokyo"));
    }
}
