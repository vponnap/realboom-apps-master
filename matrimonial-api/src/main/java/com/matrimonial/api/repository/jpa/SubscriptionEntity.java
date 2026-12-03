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

import java.time.Instant;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Table(name = "subscriptions")
public class SubscriptionEntity {

    @Id
    private String id;

    @Column(nullable = false)
    @NotBlank
    private String profileId;

    @Column(nullable = false)
    @NotBlank
    private String planId;

    @Column(nullable = false)
    @NotBlank
    private String paymentTransactionId;

    @NotNull
    private Instant startedAt;

    @NotNull
    private Instant expiresAt;

    @NotNull
    @Enumerated(EnumType.STRING)
    private DomainEnums.SubscriptionStatus status;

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
