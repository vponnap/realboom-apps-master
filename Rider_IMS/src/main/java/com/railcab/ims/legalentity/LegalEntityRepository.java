package com.railcab.ims.legalentity;

import java.util.List;
import java.util.Optional;

/**
 * Store-agnostic port. Implemented by {@code LegalEntityMongoRepositoryAdapter} or
 * {@code LegalEntityJpaRepositoryAdapter} depending on {@code railcab.ims.persistence.type}.
 */
public interface LegalEntityRepository {
    LegalEntity save(LegalEntity legalEntity);

    Optional<LegalEntity> findById(String id);

    Optional<LegalEntity> findByCodeIgnoreCase(String code);

    boolean existsByCodeIgnoreCase(String code);

    List<LegalEntity> findAll();
}
