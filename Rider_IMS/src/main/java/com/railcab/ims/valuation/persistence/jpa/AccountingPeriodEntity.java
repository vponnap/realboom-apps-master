package com.railcab.ims.valuation.persistence.jpa;

import java.time.LocalDate;

import com.railcab.ims.common.persistence.jpa.AuditInfoEmbeddable;
import com.railcab.ims.enums.ImsEnums.PeriodStatus;

import jakarta.persistence.Column;
import jakarta.persistence.Embedded;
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
 * JPA-specific persistence shape for {@link com.railcab.ims.valuation.AccountingPeriod}.
 * Mapped to/from the domain class by {@code AccountingPeriodJpaRepositoryAdapter}.
 */
@Entity
@Table(name = "accounting_periods")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AccountingPeriodEntity {

    @Id
    @Column(length = 36)
    private String id;

    @Column(name = "legal_entity_id", nullable = false, length = 36)
    private String legalEntityId;

    @Column(name = "period_start", nullable = false)
    private LocalDate periodStart;

    @Column(name = "period_end", nullable = false)
    private LocalDate periodEnd;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private PeriodStatus status;

    @Column(nullable = false)
    private int version;

    @Embedded
    private AuditInfoEmbeddable audit;
}
