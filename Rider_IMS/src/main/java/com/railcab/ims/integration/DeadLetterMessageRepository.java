package com.railcab.ims.integration;

import java.util.List;
import java.util.Optional;

public interface DeadLetterMessageRepository {
    DeadLetterMessage save(DeadLetterMessage message);

    Optional<DeadLetterMessage> findById(String id);

    List<DeadLetterMessage> findByResolvedFalse();

    long countByResolvedFalse();
}
