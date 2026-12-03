package com.railcab.ims.integration.persistence.mongo;

import java.time.Instant;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

import com.railcab.ims.enums.ImsEnums.IntegrationChannel;
import com.railcab.ims.enums.ImsEnums.IntegrationMessageStatus;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * MongoDB-specific persistence shape for {@link com.railcab.ims.integration.InboundIntegrationMessage}.
 * Mapped to/from the domain class by {@code InboundIntegrationMessageMongoRepositoryAdapter}.
 */
@Document(collection = "inbound_integration_messages")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class InboundIntegrationMessageDocument {

    @Id
    private String id;

    private IntegrationChannel channel;
    private String transactionSetOrFileName;
    private String partnerId;
    private String rawPayload;
    private IntegrationMessageStatus status;
    private String errorReason;
    private Instant receivedAt;
    private Instant processedAt;
}
