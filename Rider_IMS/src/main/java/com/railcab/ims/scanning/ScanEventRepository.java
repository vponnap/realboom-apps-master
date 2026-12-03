package com.railcab.ims.scanning;

import java.util.Optional;

/** Store-agnostic port. {@code save} is an upsert-by-id used for the idempotent-replay lookup path. */
public interface ScanEventRepository {
    ScanEvent save(ScanEvent event);

    Optional<ScanEvent> findById(String id);
}
