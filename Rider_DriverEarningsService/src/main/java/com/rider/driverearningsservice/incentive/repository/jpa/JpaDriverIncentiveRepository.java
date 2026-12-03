package com.rider.driverearningsservice.incentive.repository.jpa;

import com.rider.driverearningsservice.incentive.entity.DriverIncentiveEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;

/** Spring Data JPA binding for {@code DriverIncentiveEntity}. Not injected directly — see {@link DriverIncentiveRepositoryImpl}. */
interface JpaDriverIncentiveRepository extends JpaRepository<DriverIncentiveEntity, String> {

    List<DriverIncentiveEntity> findByDriverId(String driverId);

    List<DriverIncentiveEntity> findByDriverIdAndWeekStartDate(String driverId, LocalDate weekStartDate);
}
