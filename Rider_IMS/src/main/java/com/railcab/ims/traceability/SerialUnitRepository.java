package com.railcab.ims.traceability;

import java.util.Optional;

/**
 * Store-agnostic port. Implemented by {@code SerialUnitMongoRepositoryAdapter} or
 * {@code SerialUnitJpaRepositoryAdapter} depending on {@code railcab.ims.persistence.type}.
 */
public interface SerialUnitRepository {
    SerialUnit save(SerialUnit serialUnit);

    Optional<SerialUnit> findBySerialNumber(String serialNumber);

    boolean existsBySerialNumber(String serialNumber);
}
