package com.rider.locationservice.location.live;

import com.rider.locationservice.location.repository.DriverLocationRepository;
import com.rider.locationservice.location.repository.StoredLocation;
import com.rider.locationservice.shared.exception.LocationServiceException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class LiveFleetServiceTest {

    private static final Instant NOW = Instant.parse("2026-01-01T10:00:00Z");

    private ActiveDriverRepository active;
    private DriverLocationRepository locations;
    private LiveFleetService service;

    @BeforeEach
    void setUp() {
        active = mock(ActiveDriverRepository.class);
        locations = mock(DriverLocationRepository.class);
        service = new LiveFleetService(active, locations, Clock.fixed(NOW, ZoneOffset.UTC));
    }

    @Test
    void returnsDriversWithPositionsUsingDefaultsAndSkipsDriversWithoutPosition() {
        long since = NOW.toEpochMilli() - LiveFleetConstants.DEFAULT_ACTIVE_WITHIN_SECONDS * 1000L;
        when(active.countActiveSince(since)).thenReturn(2L);
        when(active.findActiveSince(since, 0, LiveFleetConstants.DEFAULT_PAGE_SIZE)).thenReturn(List.of("d1", "d2"));
        when(locations.findByDriverId("d1")).thenReturn(Optional.of(new StoredLocation(12.9, 77.6, 5L)));
        when(locations.findByDriverId("d2")).thenReturn(Optional.empty());

        LiveDriversPage page = service.findLive(null, null, null);

        assertThat(page.items()).containsExactly(new LiveDriver("d1", 12.9, 77.6, 5L));
        assertThat(page.total()).isEqualTo(2L);
        assertThat(page.page()).isZero();
        assertThat(page.size()).isEqualTo(LiveFleetConstants.DEFAULT_PAGE_SIZE);
        assertThat(page.generatedAtMs()).isEqualTo(NOW.toEpochMilli());
    }

    @Test
    void usesPageTimesSizeAsOffsetAndCustomWindow() {
        long since = NOW.toEpochMilli() - 30_000L;
        when(active.countActiveSince(since)).thenReturn(0L);
        when(active.findActiveSince(since, 100, 50)).thenReturn(List.of());

        LiveDriversPage page = service.findLive(2, 50, 30);

        assertThat(page.items()).isEmpty();
        assertThat(page.activeWithinSeconds()).isEqualTo(30);
        verify(active).findActiveSince(since, 100, 50);
    }

    @Test
    void rejectsOutOfRangeParametersWithoutTouchingRedis() {
        assertThatThrownBy(() -> service.findLive(-1, null, null)).isInstanceOf(LocationServiceException.class);
        assertThatThrownBy(() -> service.findLive(0, 0, null)).isInstanceOf(LocationServiceException.class);
        assertThatThrownBy(() -> service.findLive(0, LiveFleetConstants.MAX_PAGE_SIZE + 1, null))
                .isInstanceOf(LocationServiceException.class);
        assertThatThrownBy(() -> service.findLive(0, 10, 0)).isInstanceOf(LocationServiceException.class);
        assertThatThrownBy(() -> service.findLive(0, 10, LiveFleetConstants.MAX_ACTIVE_WITHIN_SECONDS + 1))
                .isInstanceOf(LocationServiceException.class);
        verifyNoInteractions(active, locations);
    }
}
