package com.rider.dispatchservice.driver.repository.jpa;

import com.rider.dispatchservice.driver.model.DriverFcmTokenEntity;
import com.rider.dispatchservice.driver.model.DriverFcmTokenId;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

/** Spring Data JPA binding for {@code driver_fcm_tokens}. Not injected directly — see {@link DriverFcmTokenRepositoryImpl}. */
interface JpaDriverFcmTokenRepository extends JpaRepository<DriverFcmTokenEntity, DriverFcmTokenId> {

    List<DriverFcmTokenEntity> findByDriverId(String driverId);
}
