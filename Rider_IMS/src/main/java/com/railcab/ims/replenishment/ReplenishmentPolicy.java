package com.railcab.ims.replenishment;

import java.math.BigDecimal;

import com.railcab.ims.common.AuditInfo;
import com.railcab.ims.enums.ImsEnums.ReplenishmentPolicyType;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * §5.8 FR-RPL-001: min/max, reorder-point, EOQ, and period-order-quantity policies at item-site
 * level. {@code id} is {@code itemId + ":" + siteId} (one policy per item per site).
 *
 * <p><b>Scope note:</b> EOQ is not computed from order/holding cost inputs — a caller who wants
 * EOQ behaviour pre-computes it externally and stores it in {@code reorderQuantity}, which this
 * policy type then just reorders up to whenever on-hand drops below {@code reorderPoint} (same
 * mechanics as REORDER_POINT). No live demand-forecast consumption (FR-RPL-003) exists —
 * {@code averageDailyDemand}/{@code demandStdDevDaily} are caller-supplied, not derived from
 * historical movement data or an external forecast service.
 */
@Data
@Builder(toBuilder = true)
@NoArgsConstructor
@AllArgsConstructor
public class ReplenishmentPolicy {

    private String id;
    private String itemId;
    private String siteId;

    private ReplenishmentPolicyType policyType;

    private BigDecimal minLevel;
    private BigDecimal maxLevel;
    private BigDecimal reorderPoint;
    private BigDecimal reorderQuantity;
    private Integer orderPeriodDays;

    private BigDecimal averageDailyDemand;
    private BigDecimal demandStdDevDaily;
    private Integer leadTimeDays;
    private Integer leadTimeStdDevDays;

    /** Target service level as a fraction, e.g. 0.95 for 95%. */
    private BigDecimal targetServiceLevel;

    private BigDecimal moq;
    private BigDecimal orderMultiple;

    @Builder.Default
    private int version = 0;

    private AuditInfo audit;

    public static String idOf(String itemId, String siteId) {
        return itemId + ":" + siteId;
    }
}
