package com.rider.dispatchservice.driver.repository;

import com.rider.dispatchservice.driver.model.DriverFcmTokenEntity;

import java.util.List;

/**
 * Persistence port for the {@code driver_fcm_tokens} table. Database-agnostic by design:
 * implementations (e.g. {@code jpa.DriverFcmTokenRepositoryImpl}) own the storage-specific
 * details, so callers can swap the backing store without touching the service layer.
 */
public interface DriverFcmTokenRepository {

    List<DriverFcmTokenEntity> findByDriverId(String driverId);
}
