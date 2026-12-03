package com.rider.dispatchservice.driver.repository.jpa;

import com.rider.dispatchservice.driver.model.DriverPayoutAccountEntity;
import com.rider.dispatchservice.driver.repository.DriverPayoutAccountRepository;
import com.rider.dispatchservice.security.TenantAccess;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

import java.util.Optional;

/** JPA/Postgres adapter for {@link DriverPayoutAccountRepository}; another organization's account is never returned. */
@Repository
@RequiredArgsConstructor
class DriverPayoutAccountRepositoryImpl implements DriverPayoutAccountRepository {

    private final JpaDriverPayoutAccountRepository jpaRepository;

    @Override
    public Optional<DriverPayoutAccountEntity> findByDriverId(String driverId) {
        return jpaRepository.findById(driverId).filter(account -> TenantAccess.canSee(account.getTenantId()));
    }

    @Override
    public DriverPayoutAccountEntity save(DriverPayoutAccountEntity account) {
        return jpaRepository.save(account);
    }
}
