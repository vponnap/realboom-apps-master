package com.railcab.ims.legalentity.persistence.jpa;

import com.railcab.ims.common.persistence.jpa.AuditInfoEmbeddable;

import jakarta.persistence.Column;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * JPA-specific persistence shape for {@link com.railcab.ims.legalentity.LegalEntity}.
 * Mapped to/from the domain class by {@code LegalEntityJpaRepositoryAdapter}.
 */
@Entity
@Table(name = "legal_entities",
        uniqueConstraints = @UniqueConstraint(name = "uq_legal_entities_code", columnNames = "code"))
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class LegalEntityEntity {

    @Id
    @Column(length = 36)
    private String id;

    @Column(nullable = false, length = 100)
    private String code;

    @Column(nullable = false, length = 200)
    private String name;

    @Column(name = "functional_currency", length = 3)
    private String functionalCurrency;

    @Column(name = "allow_negative_stock", nullable = false)
    private boolean allowNegativeStock;

    @Column(nullable = false)
    private boolean active;

    @Column(nullable = false)
    private int version;

    @Embedded
    private AuditInfoEmbeddable audit;
}
