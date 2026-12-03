package com.railcab.ims.integration.persistence.jpa;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * JPA-specific persistence shape for {@link com.railcab.ims.integration.DeadLetterMessage}.
 * Mapped to/from the domain class by {@code DeadLetterMessageJpaRepositoryAdapter}.
 */
@Entity
@Table(name = "dead_letter_messages")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DeadLetterMessageEntity {

    @Id
    @Column(length = 36)
    private String id;

    @Column(name = "source_interface", nullable = false, length = 100)
    private String sourceInterface;

    @Column(columnDefinition = "TEXT")
    private String payload;

    @Column(name = "error_reason", length = 500)
    private String errorReason;

    @Column(name = "received_at", nullable = false)
    private Instant receivedAt;

    @Column(name = "retry_count", nullable = false)
    private int retryCount;

    @Column(nullable = false)
    private boolean resolved;
}
