package com.rider.dispatchservice.driver.service;

import com.rider.dispatchservice.driver.model.DriverOnlineSessionEntity;
import com.rider.dispatchservice.driver.repository.DriverOnlineSessionRepository;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class DriverOnlineTimeServiceTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2026, 10, 11, 11, 0);
    private final DriverOnlineSessionRepository sessions = mock(DriverOnlineSessionRepository.class);
    private final Clock clock = Clock.fixed(NOW.toInstant(ZoneOffset.UTC), ZoneOffset.UTC);
    private final DriverOnlineTimeService service = new DriverOnlineTimeService(sessions, clock);

    private static DriverOnlineSessionEntity session(LocalDateTime start, LocalDateTime end) {
        DriverOnlineSessionEntity s = new DriverOnlineSessionEntity("d1", start);
        s.setEndedAt(end);
        return s;
    }

    @Test
    void goingOnlineOpensASession() {
        when(sessions.findOpen("d1")).thenReturn(Optional.empty());

        service.recordTransition("d1", false, true);

        ArgumentCaptor<DriverOnlineSessionEntity> saved = ArgumentCaptor.forClass(DriverOnlineSessionEntity.class);
        verify(sessions).save(saved.capture());
        assertEquals(NOW, saved.getValue().getStartedAt());
        assertNull(saved.getValue().getEndedAt());
    }

    @Test
    void goingOnlineWhileASessionIsOpenDoesNotOpenASecond() {
        when(sessions.findOpen("d1")).thenReturn(Optional.of(session(NOW.minusHours(1), null)));

        service.recordTransition("d1", true, true);

        verify(sessions, never()).save(any());
    }

    @Test
    void goingOfflineClosesTheOpenSession() {
        DriverOnlineSessionEntity open = session(NOW.minusHours(2), null);
        when(sessions.findOpen("d1")).thenReturn(Optional.of(open));

        service.recordTransition("d1", true, false);

        assertEquals(NOW, open.getEndedAt());
        verify(sessions).save(open);
    }

    @Test
    void staysOfflineDoesNothing() {
        service.recordTransition("d1", false, false);

        verify(sessions, never()).findOpen(any());
    }

    @Test
    void sumsClosedAndOpenSessionsAndClipsAtMidnight() {
        LocalDateTime midnight = NOW.toLocalDate().atStartOfDay();
        when(sessions.findOverlapping(any(), any(), any())).thenReturn(List.of(
                session(midnight.minusHours(1), midnight.plusHours(1)),   // 1h of it falls today
                session(NOW.minusMinutes(90), NOW.minusMinutes(30)),      // 1h
                session(NOW.minusMinutes(30), null)));                    // 0.5h, still open

        assertEquals(2.5, service.onlineHoursToday("d1"));
    }
}
