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
import jakarta.validation.constraints.Positive;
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
@Table(name = "credit_packs")
public class CreditPackEntity {

    @Id
    private String id;

    @Column(nullable = false)
    @NotBlank
    private String name;

    @NotNull
    @Enumerated(EnumType.STRING)
    private DomainEnums.CreditType creditType;

    @Positive
    private int creditAmount;

    @Column(nullable = false, precision = 15, scale = 2)
    @NotNull
    private BigDecimal price;

    @Column(nullable = false)
    @NotBlank
    private String currency;

    private boolean active;

    @NotNull
    private Instant createdAt;

    @PrePersist
    void ensureId() {
        if (id == null) {
            id = UUID.randomUUID().toString();
        }
    }
}
