package com.rider.customerservice.corporate.repository;

import com.rider.customerservice.corporate.entity.CorporateEmployeeEntity;

import java.util.List;
import java.util.Optional;

/**
 * Database-agnostic persistence port for corporate employees. Implementations (e.g.
 * {@code jpa.CorporateEmployeeRepositoryImpl}) own the storage-specific details, so callers
 * can swap the backing store without touching the service layer.
 */
public interface CorporateEmployeeRepository {

    CorporateEmployeeEntity save(CorporateEmployeeEntity employee);

    Optional<CorporateEmployeeEntity> findByCustomerIdAndActive(String customerId, boolean active);

    List<CorporateEmployeeEntity> findByCorporateAccountId(String corporateAccountId);
}
