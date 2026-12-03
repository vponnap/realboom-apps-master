package com.rider.dispatchservice.driver.repository.jpa;

import com.rider.dispatchservice.driver.model.DriverPayoutAccountEntity;
import org.springframework.data.jpa.repository.JpaRepository;

/** Spring Data JPA binding for {@code driver_payout_accounts}. Not injected directly — see {@link DriverPayoutAccountRepositoryImpl}. */
interface JpaDriverPayoutAccountRepository extends JpaRepository<DriverPayoutAccountEntity, String> {
}
