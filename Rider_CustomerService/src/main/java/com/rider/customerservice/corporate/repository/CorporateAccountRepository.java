package com.rider.customerservice.corporate.repository;

import com.rider.customerservice.corporate.entity.CorporateAccountEntity;

import java.util.Optional;

/**
 * Database-agnostic persistence port for corporate accounts. Implementations (e.g.
 * {@code jpa.CorporateAccountRepositoryImpl}) own the storage-specific details, so callers
 * can swap the backing store without touching the service layer.
 */
public interface CorporateAccountRepository {

    CorporateAccountEntity save(CorporateAccountEntity account);

    Optional<CorporateAccountEntity> findById(String id);

    /**
     * The account with this GSTIN that the caller should see: its own organization's first, else the unowned one,
     * never another organization's; for an unrestricted caller the unowned one, else the oldest. Never throws on
     * several matches (the same GSTIN may exist in several organizations).
     */
    Optional<CorporateAccountEntity> findByGstin(String gstin);

    /** True when the GSTIN is already held within the given organization (null = the unowned rows). */
    boolean existsByGstinInOrganization(String gstin, String tenantId);
}
