package com.railcab.ims.replenishment.persistence.mongo;

import java.math.BigDecimal;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

import com.railcab.ims.common.persistence.mongo.AuditInfoDocument;
import com.railcab.ims.enums.ImsEnums.ReplenishmentPolicyType;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * MongoDB-specific persistence shape for {@link com.railcab.ims.replenishment.ReplenishmentPolicy}.
 * Mapped to/from the domain class by {@code ReplenishmentPolicyMongoRepositoryAdapter}.
 */
@Document(collection = "replenishment_policies")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ReplenishmentPolicyDocument {

    @Id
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

    private BigDecimal targetServiceLevel;

    private BigDecimal moq;
    private BigDecimal orderMultiple;

    private int version;

    private AuditInfoDocument audit;
}
