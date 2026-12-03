package com.rider.dispatchservice.driver.service;

import com.rider.dispatchservice.driver.model.DriverOnlineSessionEntity;
import com.rider.dispatchservice.driver.repository.DriverOnlineSessionRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.LocalTime;

/**
 * Keeps the record of when a driver was online and answers "how long today". A session opens when the driver goes
 * online and closes when they go offline (by choice, by losing their heartbeat, or by being suspended); moving between
 * AVAILABLE, OFFERED, BUSY and ON_TRIP is still online and changes nothing here.
 */
@Service
@RequiredArgsConstructor
public class DriverOnlineTimeService {

    private static final double SECONDS_PER_HOUR = 3600.0;
    private static final double ROUNDING_SCALE = 100.0;

    private final DriverOnlineSessionRepository sessions;
    private final Clock clock;

    /**
     * Records the driver's online flag after a status change. Safe to repeat: "online" while a session is already open,
     * or "offline" with none open, changes nothing; "online" with no open session (a driver who was already online when
     * tracking began) opens one.
     */
    @Transactional
    public void recordTransition(String driverId, boolean wasOnline, boolean isOnline) {
        if (!wasOnline && !isOnline) {
            return;
        }
        LocalDateTime now = LocalDateTime.now(clock);
        var open = sessions.findOpen(driverId);
        if (isOnline) {
            if (open.isEmpty()) {
                sessions.save(new DriverOnlineSessionEntity(driverId, now));
            }
        } else {
            open.ifPresent(session -> {
                session.setEndedAt(now);
                sessions.save(session);
            });
        }
    }

    /** Hours the driver has been online since midnight (an open session counts up to now), to two decimals. */
    @Transactional(readOnly = true)
    public double onlineHoursToday(String driverId) {
        LocalDateTime now = LocalDateTime.now(clock);
        LocalDateTime startOfDay = now.toLocalDate().atTime(LocalTime.MIN);
        long seconds = 0;
        for (DriverOnlineSessionEntity session : sessions.findOverlapping(driverId, startOfDay, now)) {
            LocalDateTime from = session.getStartedAt().isBefore(startOfDay) ? startOfDay : session.getStartedAt();
            LocalDateTime to = session.getEndedAt() == null || session.getEndedAt().isAfter(now) ? now : session.getEndedAt();
            if (to.isAfter(from)) {
                seconds += Duration.between(from, to).getSeconds();
            }
        }
        return Math.round(seconds / SECONDS_PER_HOUR * ROUNDING_SCALE) / ROUNDING_SCALE;
    }
}
