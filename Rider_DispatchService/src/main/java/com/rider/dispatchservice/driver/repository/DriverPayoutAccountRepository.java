package com.rider.dispatchservice.driver.repository;

import com.rider.dispatchservice.driver.model.DriverPayoutAccountEntity;

import java.util.Optional;

/** Persistence port for the {@code driver_payout_accounts} table. */
public interface DriverPayoutAccountRepository {

    /** The driver's payout account, when there is one and it belongs to an organization the caller may reach. */
    Optional<DriverPayoutAccountEntity> findByDriverId(String driverId);

    DriverPayoutAccountEntity save(DriverPayoutAccountEntity account);
}
