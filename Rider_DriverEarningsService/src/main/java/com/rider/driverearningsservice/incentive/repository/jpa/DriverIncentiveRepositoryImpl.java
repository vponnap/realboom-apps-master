package com.rider.driverearningsservice.incentive.repository.jpa;

import com.rider.driverearningsservice.incentive.entity.DriverIncentiveEntity;
import com.rider.driverearningsservice.incentive.repository.DriverIncentiveRepository;
import com.rider.driverearningsservice.security.TenantAccess;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.List;

/** JPA/Postgres adapter for {@link DriverIncentiveRepository}. */
@Repository
@RequiredArgsConstructor
class DriverIncentiveRepositoryImpl implements DriverIncentiveRepository {

    private final JpaDriverIncentiveRepository jpaRepository;

    @Override
    public DriverIncentiveEntity save(DriverIncentiveEntity incentive) {
        return jpaRepository.save(incentive);
    }

    @Override
    public List<DriverIncentiveEntity> findByDriverId(String driverId) {
        return jpaRepository.findByDriverId(driverId).stream()
                .filter(i -> TenantAccess.canSee(i.getTenantId()))
                .toList();
    }

    @Override
    public List<DriverIncentiveEntity> findByDriverIdAndWeekStartDate(String driverId, LocalDate weekStartDate) {
        return jpaRepository.findByDriverIdAndWeekStartDate(driverId, weekStartDate).stream()
                .filter(i -> TenantAccess.canSee(i.getTenantId()))
                .toList();
    }
}
