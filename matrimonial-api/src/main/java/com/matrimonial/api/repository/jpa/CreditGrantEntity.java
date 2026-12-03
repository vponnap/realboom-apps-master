package com.matrimonial.api.repository.jpa;

import com.matrimonial.api.domain.DomainEnums;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Table(name = "credit_grants", uniqueConstraints = @UniqueConstraint(name = "UK_credit_grants_payment_transaction_id", columnNames = "payment_transaction_id"))
public class CreditGrantEntity {

    @Id
    private String id;

    @Column(nullable = false)
    @NotBlank
    private String profileId;

    @NotNull
    @Enumerated(EnumType.STRING)
    private DomainEnums.CreditType creditType;

    private int creditAmount;

    @Column(nullable = false)
    @NotBlank
    private String paymentTransactionId;

    @NotNull
    private Instant createdAt;

    @PrePersist
    void ensureId() {
        if (id == null) {
            id = UUID.randomUUID().toString();
        }
    }
}
