package com.rider.customerservice.customer.repository.jpa;

import com.rider.customerservice.customer.repository.TrustedContactAlertRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

/** JPA/Postgres adapter for {@link TrustedContactAlertRepository}. */
@Repository
@RequiredArgsConstructor
class TrustedContactAlertRepositoryImpl implements TrustedContactAlertRepository {

    private final JpaTrustedContactAlertRepository jpaRepository;

    @Override
    public void deleteByCustomerId(String customerId) {
        jpaRepository.deleteByCustomerId(customerId);
    }
}
