package com.railcab.ims.replenishment;

import java.util.Optional;

/**
 * Store-agnostic port. Implemented by {@code ReplenishmentPolicyMongoRepositoryAdapter} or
 * {@code ReplenishmentPolicyJpaRepositoryAdapter} depending on {@code railcab.ims.persistence.type}.
 */
public interface ReplenishmentPolicyRepository {
    ReplenishmentPolicy save(ReplenishmentPolicy policy);

    Optional<ReplenishmentPolicy> findById(String id);
}
