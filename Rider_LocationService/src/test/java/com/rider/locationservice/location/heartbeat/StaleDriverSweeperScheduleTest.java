package com.rider.locationservice.location.heartbeat;

import com.rider.locationservice.config.LocationSettings;
import com.rider.locationservice.geo.GeoIndexProperties;
import com.rider.locationservice.geo.LocationFilterProperties;
import com.rider.locationservice.location.service.DriverLocationService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/** The scheduled entry point: switch honoured, never throws. */
class StaleDriverSweeperScheduleTest {

    private DriverHeartbeatRepository heartbeats;
    private HeartbeatProperties properties;
    private StaleDriverSweeper sweeper;

    @BeforeEach
    void setUp() {
        heartbeats = mock(DriverHeartbeatRepository.class);
        properties = new HeartbeatProperties();
        sweeper = new StaleDriverSweeper(heartbeats, mock(DriverStatusGateway.class), mock(DriverLocationService.class),
                properties, new LocationSettings(properties, new GeoIndexProperties(), new LocationFilterProperties()),
                Clock.fixed(Instant.parse("2026-01-01T00:00:00Z"), ZoneOffset.UTC));
    }

    @Test
    void disabledSweeperDoesNothing() {
        properties.setEnabled(false);

        sweeper.scheduledSweep();

        verifyNoInteractions(heartbeats);
    }

    @Test
    void enabledSweeperRunsAQuery() {
        sweeper.scheduledSweep();

        verify(heartbeats).findSilentSince(anyLong(), anyInt());
    }

    @Test
    void redisFailureIsSwallowedSoTheScheduleSurvives() {
        when(heartbeats.findSilentSince(anyLong(), anyInt())).thenThrow(new IllegalStateException("redis down"));

        assertThatCode(() -> sweeper.scheduledSweep()).doesNotThrowAnyException();
    }
}
