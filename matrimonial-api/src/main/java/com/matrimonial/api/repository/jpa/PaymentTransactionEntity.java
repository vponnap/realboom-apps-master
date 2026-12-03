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
@Table(name = "payment_transactions")
public class PaymentTransactionEntity {

    @Id
    private String id;

    @Column(nullable = false)
    @NotBlank
    private String profileId;

    @NotNull
    @Enumerated(EnumType.STRING)
    private DomainEnums.PaymentTransactionType type;

    @Column(nullable = false)
    @NotBlank
    private String referenceId;

    @Column(nullable = false, precision = 15, scale = 2)
    @NotNull
    private BigDecimal amount;

    @Column(nullable = false)
    @NotBlank
    private String currency;

    @NotNull
    @Enumerated(EnumType.STRING)
    private DomainEnums.PaymentStatus status;

    @NotNull
    @Enumerated(EnumType.STRING)
    private DomainEnums.PaymentGatewayType gatewayType;

    private String gatewayReference;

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
