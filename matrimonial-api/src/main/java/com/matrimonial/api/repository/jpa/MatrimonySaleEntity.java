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
import java.time.LocalDate;
import java.util.UUID;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Persistence form of {@link com.matrimonial.api.domain.sales.MatrimonySale} (table matrimony_sales). */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Table(name = "matrimony_sales", uniqueConstraints = {
        @UniqueConstraint(name = "uk_matrimony_sales_event_id", columnNames = "event_id")
}, indexes = {
        @Index(name = "idx_matrimony_sales_tenant_id", columnList = "tenant_id"),
        @Index(name = "idx_matrimony_sales_profile_id", columnList = "profile_id"),
        @Index(name = "idx_matrimony_sales_status_next_attempt", columnList = "status, next_attempt_at, created_at")
})
public class MatrimonySaleEntity {
    @Id
    private String id;

    @Column(length = 64, nullable = false)
    private String tenantId;

    @Column(length = 200, nullable = false)
    private String eventId;

    @Enumerated(EnumType.STRING)
    @Column(length = 30, nullable = false)
    private MatrimonySaleEnums.SaleKind kind;

    @Enumerated(EnumType.STRING)
    @Column(length = 20, nullable = false)
    private MatrimonySaleEnums.PaymentSource source;

    @Column(length = 255, nullable = false)
    private String referenceId;

    @Column(length = 255, nullable = false)
    private String profileId;

    @Column(length = 255)
    private String customerUserId;

    @Column(length = 255)
    private String collectorUserId;

    @Enumerated(EnumType.STRING)
    @Column(length = 20)
    private MatrimonySaleEnums.OperatorType operatorType;

    @Column(length = 64)
    private String franchiseId;

    @Column(length = 255)
    private String agentUserId;

    @Column(nullable = false, precision = 15, scale = 2)
    private BigDecimal amount;

    @Column(precision = 15, scale = 2)
    private BigDecimal refundedAmount;

    private Instant firstSentAt;

    @Column(length = 3, nullable = false)
    private String currency;

    @Column(nullable = false)
    private LocalDate occurredOn;

    @Enumerated(EnumType.STRING)
    @Column(length = 20, nullable = false)
    private MatrimonySaleEnums.PostingStatus status;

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
