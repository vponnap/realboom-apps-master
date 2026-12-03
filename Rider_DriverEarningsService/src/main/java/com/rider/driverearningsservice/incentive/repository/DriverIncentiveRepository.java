package com.rider.driverearningsservice.incentive.repository;

import com.rider.driverearningsservice.incentive.entity.DriverIncentiveEntity;

import java.time.LocalDate;
import java.util.List;

/**
 * Persistence port for {@code DriverIncentiveEntity} — database-agnostic by design.
 * The actual Spring Data JPA binding lives in {@code jpa.DriverIncentiveRepositoryImpl}.
 */
public interface DriverIncentiveRepository {

    DriverIncentiveEntity save(DriverIncentiveEntity incentive);

    List<DriverIncentiveEntity> findByDriverId(String driverId);

    List<DriverIncentiveEntity> findByDriverIdAndWeekStartDate(String driverId, LocalDate weekStartDate);
}
