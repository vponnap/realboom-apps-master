package com.railcab.ims.replenishment.persistence.jpa;

import java.math.BigDecimal;

import com.railcab.ims.common.persistence.jpa.AuditInfoEmbeddable;
import com.railcab.ims.enums.ImsEnums.ReplenishmentPolicyType;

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
 * JPA-specific persistence shape for {@link com.railcab.ims.replenishment.ReplenishmentPolicy}.
 * Mapped to/from the domain class by {@code ReplenishmentPolicyJpaRepositoryAdapter}.
 */
@Entity
@Table(name = "replenishment_policies")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ReplenishmentPolicyEntity {

    /** {@code itemId + ":" + siteId} — see {@link com.railcab.ims.replenishment.ReplenishmentPolicy#idOf}. */
    @Id
    @Column(length = 100)
    private String id;

    @Column(name = "item_id", nullable = false, length = 36)
    private String itemId;

    @Column(name = "site_id", nullable = false, length = 36)
    private String siteId;

    @Enumerated(EnumType.STRING)
    @Column(name = "policy_type", nullable = false, length = 30)
    private ReplenishmentPolicyType policyType;

    @Column(name = "min_level", precision = 18, scale = 6)
    private BigDecimal minLevel;

    @Column(name = "max_level", precision = 18, scale = 6)
    private BigDecimal maxLevel;

    @Column(name = "reorder_point", precision = 18, scale = 6)
    private BigDecimal reorderPoint;

    @Column(name = "reorder_quantity", precision = 18, scale = 6)
    private BigDecimal reorderQuantity;

    @Column(name = "order_period_days")
    private Integer orderPeriodDays;

    @Column(name = "average_daily_demand", precision = 18, scale = 6)
    private BigDecimal averageDailyDemand;

    @Column(name = "demand_std_dev_daily", precision = 18, scale = 6)
    private BigDecimal demandStdDevDaily;

    @Column(name = "lead_time_days")
    private Integer leadTimeDays;

    @Column(name = "lead_time_std_dev_days")
    private Integer leadTimeStdDevDays;

    /** Fraction, e.g. 0.9500 for 95%. */
    @Column(name = "target_service_level", precision = 5, scale = 4)
    private BigDecimal targetServiceLevel;

    @Column(precision = 18, scale = 6)
    private BigDecimal moq;

    @Column(name = "order_multiple", precision = 18, scale = 6)
    private BigDecimal orderMultiple;

    @Column(nullable = false)
    private int version;

    @Embedded
    private AuditInfoEmbeddable audit;
}
