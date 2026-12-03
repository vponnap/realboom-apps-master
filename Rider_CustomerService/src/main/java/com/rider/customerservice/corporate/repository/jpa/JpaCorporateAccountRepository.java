package com.rider.customerservice.corporate.repository.jpa;

import com.rider.customerservice.corporate.entity.CorporateAccountEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

/** Spring Data JPA binding for {@code corporate_accounts}. Not injected directly — see {@link CorporateAccountRepositoryImpl}. */
interface JpaCorporateAccountRepository extends JpaRepository<CorporateAccountEntity, String> {

    List<CorporateAccountEntity> findByGstinOrderByCreatedAtAsc(String gstin);

    boolean existsByGstinAndTenantId(String gstin, String tenantId);

    boolean existsByGstinAndTenantIdIsNull(String gstin);
}
