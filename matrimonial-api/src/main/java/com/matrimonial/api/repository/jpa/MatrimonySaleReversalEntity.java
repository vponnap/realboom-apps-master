package com.matrimonial.api.repository.jpa;

import com.matrimonial.api.domain.sales.MatrimonySaleEnums;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.persistence.Version;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Persistence form of {@link com.matrimonial.api.domain.sales.MatrimonySaleReversal} (table matrimony_sale_reversals). */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Table(name = "matrimony_sale_reversals", uniqueConstraints = {
        @UniqueConstraint(name = "uk_matrimony_sale_reversals_event_id", columnNames = "event_id")
}, indexes = {
        @Index(name = "idx_matrimony_sale_reversals_tenant_id", columnList = "tenant_id"),
        @Index(name = "idx_matrimony_sale_reversals_sale_event_id", columnList = "sale_event_id"),
        @Index(name = "idx_matrimony_sale_reversals_status_next_attempt", columnList = "status, next_attempt_at, created_at")
})
public class MatrimonySaleReversalEntity {
    @Id
    private String id;

    @Column(length = 64, nullable = false)
    private String tenantId;

    @Column(length = 200, nullable = false)
    private String eventId;

    @Column(length = 200, nullable = false)
    private String saleEventId;

    @Column(length = 255, nullable = false)
    private String refundId;

    @Column(length = 255)
    private String paymentTransactionId;

    @Column(nullable = false, precision = 15, scale = 2)
    private BigDecimal amount;

    @Column(length = 3, nullable = false)
    private String currency;

    @Enumerated(EnumType.STRING)
    @Column(length = 30, nullable = false)
    private MatrimonySaleEnums.ReversalStatus status;

    @Column(nullable = false)
    private int attempts;

    private Instant nextAttemptAt;

    @Column(length = 500)
    private String lastError;

    private Instant postedAt;

    @Column(nullable = false)
    private Instant createdAt;

    @Column(nullable = false)
    private Instant updatedAt;

    @Version
    private Long version;

    @PrePersist
    void ensureId() {
        if (id == null) {
            id = UUID.randomUUID().toString();
        }
    }
}
