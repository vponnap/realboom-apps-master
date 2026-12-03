package com.railcab.ims.scanning;

import java.util.Optional;

/**
 * Store-agnostic port. Implemented by {@code DeviceMongoRepositoryAdapter} or
 * {@code DeviceJpaRepositoryAdapter} depending on {@code railcab.ims.persistence.type}.
 */
public interface DeviceRepository {
    Device save(Device device);

    Optional<Device> findById(String id);
}
