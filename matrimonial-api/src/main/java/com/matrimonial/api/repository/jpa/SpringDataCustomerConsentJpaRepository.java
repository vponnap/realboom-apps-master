package com.matrimonial.api.repository.jpa;

import com.matrimonial.api.domain.ConsentPurpose;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

interface SpringDataCustomerConsentJpaRepository extends JpaRepository<CustomerConsentEntity, String> {
    List<CustomerConsentEntity> findByCustomerUserId(String customerUserId);

    Optional<CustomerConsentEntity> findByCustomerUserIdAndPurpose(String customerUserId, ConsentPurpose purpose);
}
