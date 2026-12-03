package com.rider.customerservice.corporate.repository.jpa;

import com.rider.customerservice.corporate.entity.CorporateAccountEntity;
import com.rider.customerservice.corporate.repository.CorporateAccountRepository;
import com.rider.customerservice.security.OrganizationRowChooser;
import com.rider.customerservice.security.TenantAccess;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;
import org.springframework.util.StringUtils;

import java.util.Optional;

/** JPA/Postgres adapter for {@link CorporateAccountRepository}. */
@Repository
@RequiredArgsConstructor
class CorporateAccountRepositoryImpl implements CorporateAccountRepository {

    private final JpaCorporateAccountRepository jpaRepository;

    @Override
    public CorporateAccountEntity save(CorporateAccountEntity account) {
        return jpaRepository.save(account);
    }

    @Override
    public Optional<CorporateAccountEntity> findById(String id) {
        return jpaRepository.findById(id).filter(a -> TenantAccess.canSee(a.getTenantId()));
    }

    @Override
    public Optional<CorporateAccountEntity> findByGstin(String gstin) {
        return OrganizationRowChooser.choose(jpaRepository.findByGstinOrderByCreatedAtAsc(gstin),
                CorporateAccountEntity::getTenantId, TenantAccess.scope());
    }

    @Override
    public boolean existsByGstinInOrganization(String gstin, String tenantId) {
        return StringUtils.hasText(tenantId)
                ? jpaRepository.existsByGstinAndTenantId(gstin, tenantId)
                : jpaRepository.existsByGstinAndTenantIdIsNull(gstin);
    }
}
