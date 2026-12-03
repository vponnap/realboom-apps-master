package com.rider.dispatchservice.driver.repository.jpa;

import com.rider.dispatchservice.driver.model.DriverFcmTokenEntity;
import com.rider.dispatchservice.driver.repository.DriverFcmTokenRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

import java.util.List;

/** JPA/Postgres adapter for {@link DriverFcmTokenRepository}. */
@Repository
@RequiredArgsConstructor
class DriverFcmTokenRepositoryImpl implements DriverFcmTokenRepository {

    private final JpaDriverFcmTokenRepository jpaRepository;

    @Override
    public List<DriverFcmTokenEntity> findByDriverId(String driverId) {
        return jpaRepository.findByDriverId(driverId);
    }
}
