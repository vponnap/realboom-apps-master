package com.rider.dispatchservice.driver.repository;

import com.rider.dispatchservice.driver.model.DriverOnlineSessionEntity;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

/** Persistence port for {@code driver_online_session}; implementations own the storage details. */
public interface DriverOnlineSessionRepository {

    DriverOnlineSessionEntity save(DriverOnlineSessionEntity session);

    /** The driver's session that has not ended yet, if any. */
    Optional<DriverOnlineSessionEntity> findOpen(String driverId);

    /** Sessions that overlap {@code [from, to]}: started before {@code to} and not ended before {@code from}. */
    List<DriverOnlineSessionEntity> findOverlapping(String driverId, LocalDateTime from, LocalDateTime to);
}
