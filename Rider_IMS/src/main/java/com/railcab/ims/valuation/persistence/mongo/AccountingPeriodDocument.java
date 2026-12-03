package com.railcab.ims.valuation.persistence.mongo;

import java.time.LocalDate;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

import com.railcab.ims.common.persistence.mongo.AuditInfoDocument;
import com.railcab.ims.enums.ImsEnums.PeriodStatus;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * MongoDB-specific persistence shape for {@link com.railcab.ims.valuation.AccountingPeriod}.
 * Mapped to/from the domain class by {@code AccountingPeriodMongoRepositoryAdapter}.
 */
@Document(collection = "accounting_periods")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AccountingPeriodDocument {

    @Id
    private String id;

    private String legalEntityId;
    private LocalDate periodStart;
    private LocalDate periodEnd;
    private PeriodStatus status;
    private int version;

    private AuditInfoDocument audit;
}
