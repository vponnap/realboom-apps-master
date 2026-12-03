package com.rider.customerservice.corporate.repository.jpa;

import com.rider.customerservice.corporate.entity.CorporateEmployeeEntity;
import com.rider.customerservice.corporate.repository.CorporateEmployeeRepository;
import com.rider.customerservice.security.TenantAccess;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

/** JPA/Postgres adapter for {@link CorporateEmployeeRepository}. */
@Repository
@RequiredArgsConstructor
class CorporateEmployeeRepositoryImpl implements CorporateEmployeeRepository {

    private final JpaCorporateEmployeeRepository jpaRepository;

    @Override
    public CorporateEmployeeEntity save(CorporateEmployeeEntity employee) {
        return jpaRepository.save(employee);
    }

    @Override
    public Optional<CorporateEmployeeEntity> findByCustomerIdAndActive(String customerId, boolean active) {
        return jpaRepository.findByCustomerIdAndActive(customerId, active)
                .filter(e -> TenantAccess.canSee(e.getTenantId()));
    }

    @Override
    public List<CorporateEmployeeEntity> findByCorporateAccountId(String corporateAccountId) {
        return jpaRepository.findByCorporateAccountId(corporateAccountId).stream()
                .filter(e -> TenantAccess.canSee(e.getTenantId()))
                .toList();
    }
}
