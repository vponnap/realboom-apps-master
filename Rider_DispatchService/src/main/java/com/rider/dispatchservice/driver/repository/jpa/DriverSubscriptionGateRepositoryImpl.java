package com.rider.dispatchservice.driver.repository.jpa;

import com.rider.dispatchservice.driver.model.DriverSubscriptionGateEntity;
import com.rider.dispatchservice.driver.repository.DriverSubscriptionGateRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

import java.util.Optional;

/** JPA/Postgres adapter for {@link DriverSubscriptionGateRepository}; an answer kept for another organization is never returned. */
@Repository
@RequiredArgsConstructor
class DriverSubscriptionGateRepositoryImpl implements DriverSubscriptionGateRepository {

    private final JpaDriverSubscriptionGateRepository jpaRepository;

    @Override
    public Optional<DriverSubscriptionGateEntity> find(String driverId, String tenantId) {
        return jpaRepository.findById(driverId).filter(answer -> answer.getTenantId().equals(tenantId));
    }

    @Override
    public DriverSubscriptionGateEntity save(DriverSubscriptionGateEntity answer) {
        return jpaRepository.save(answer);
    }
}
