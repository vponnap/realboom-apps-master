package com.rider.dispatchservice.driver.repository;

import com.rider.dispatchservice.driver.model.DriverSubscriptionGateEntity;

import java.util.Optional;

/** Persistence port for {@code driver_subscription_gate}: the last subscription answer per driver. */
public interface DriverSubscriptionGateRepository {

    /** The last answer for the driver in their organization (an answer kept for another organization is not returned). */
    Optional<DriverSubscriptionGateEntity> find(String driverId, String tenantId);

    DriverSubscriptionGateEntity save(DriverSubscriptionGateEntity answer);
}
