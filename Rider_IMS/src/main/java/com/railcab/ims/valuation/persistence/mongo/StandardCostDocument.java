package com.railcab.ims.valuation.persistence.mongo;

import java.math.BigDecimal;
import java.time.LocalDate;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * MongoDB-specific persistence shape for {@link com.railcab.ims.valuation.StandardCost}.
 * Mapped to/from the domain class by {@code StandardCostMongoRepositoryAdapter}.
 */
@Document(collection = "standard_costs")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class StandardCostDocument {

    @Id
    private String id;

    private String itemId;
    private String legalEntityId;
    private BigDecimal cost;
    private String currency;
    private LocalDate effectiveFrom;
    private int version;
}
