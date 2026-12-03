package com.rider.customerservice.corporate.repository.jpa;

import com.rider.customerservice.corporate.entity.CorporateEmployeeEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

/** Spring Data JPA binding for {@code corporate_employees}. Not injected directly — see {@link CorporateEmployeeRepositoryImpl}. */
interface JpaCorporateEmployeeRepository extends JpaRepository<CorporateEmployeeEntity, String> {

    Optional<CorporateEmployeeEntity> findByCustomerIdAndActive(String customerId, boolean active);

    List<CorporateEmployeeEntity> findByCorporateAccountId(String corporateAccountId);
}
