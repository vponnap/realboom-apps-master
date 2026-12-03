package com.rider.dispatchservice.driver.repository.jpa;

import com.rider.dispatchservice.driver.model.DriverSubscriptionGateEntity;
import org.springframework.data.jpa.repository.JpaRepository;

/** Spring Data JPA binding for {@code driver_subscription_gate}. Not injected directly — see {@link DriverSubscriptionGateRepositoryImpl}. */
interface JpaDriverSubscriptionGateRepository extends JpaRepository<DriverSubscriptionGateEntity, String> {
}
