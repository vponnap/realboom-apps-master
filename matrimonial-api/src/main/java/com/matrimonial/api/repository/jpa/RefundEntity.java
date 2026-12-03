package com.matrimonial.api.repository.jpa;

import com.matrimonial.api.domain.DomainEnums;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Table(name = "refunds")
public class RefundEntity {

    @Id
    private String id;

    @NotBlank
    @Column(unique = true)
    private String paymentTransactionId;

    @NotBlank
    private String profileId;

    @NotNull
    @Column(precision = 15, scale = 2)
    private BigDecimal amount;

    @NotBlank
    private String currency;

    @NotNull
    @Enumerated(EnumType.STRING)
    private DomainEnums.RefundStatus status;

    @NotBlank
    private String issuedByUserId;

    @NotBlank
    @Column(length = 1000)
    private String reason;

    private String gatewayReference;

    @Column(length = 1000)
    private String entitlementOutcome;

    @Column(length = 1000)
    private String failureReason;

    @NotNull
    private Instant createdAt;

    @NotNull
    private Instant updatedAt;

    @PrePersist
    void ensureId() {
        if (id == null) {
            id = UUID.randomUUID().toString();
        }
    }
}
