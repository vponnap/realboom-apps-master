package com.railcab.ims.integration.persistence.jpa;

import java.time.Instant;

import com.railcab.ims.enums.ImsEnums.IntegrationChannel;
import com.railcab.ims.enums.ImsEnums.IntegrationMessageStatus;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * JPA-specific persistence shape for {@link com.railcab.ims.integration.InboundIntegrationMessage}.
 * Mapped to/from the domain class by {@code InboundIntegrationMessageJpaRepositoryAdapter}.
 */
@Entity
@Table(name = "inbound_integration_messages")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class InboundIntegrationMessageEntity {

    @Id
    @Column(length = 36)
    private String id;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private IntegrationChannel channel;

    @Column(name = "transaction_set_or_file_name", nullable = false, length = 100)
    private String transactionSetOrFileName;

    @Column(name = "partner_id", length = 100)
    private String partnerId;

    @Column(name = "raw_payload", columnDefinition = "TEXT")
    private String rawPayload;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private IntegrationMessageStatus status;

    @Column(name = "error_reason", length = 500)
    private String errorReason;

    @Column(name = "received_at", nullable = false)
    private Instant receivedAt;

    @Column(name = "processed_at")
    private Instant processedAt;
}
