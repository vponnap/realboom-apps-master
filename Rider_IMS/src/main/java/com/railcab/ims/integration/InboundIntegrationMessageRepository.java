package com.railcab.ims.integration;

import java.util.Optional;

public interface InboundIntegrationMessageRepository {
    InboundIntegrationMessage save(InboundIntegrationMessage message);

    Optional<InboundIntegrationMessage> findById(String id);

    long countByStatus(com.railcab.ims.enums.ImsEnums.IntegrationMessageStatus status);
}
