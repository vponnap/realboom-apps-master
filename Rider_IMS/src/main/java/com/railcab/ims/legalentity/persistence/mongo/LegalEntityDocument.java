package com.railcab.ims.legalentity.persistence.mongo;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

import com.railcab.ims.common.persistence.mongo.AuditInfoDocument;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * MongoDB-specific persistence shape for {@link com.railcab.ims.legalentity.LegalEntity}.
 * Mapped to/from the domain class by {@code LegalEntityMongoRepositoryAdapter}.
 */
@Document(collection = "legal_entities")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class LegalEntityDocument {

    @Id
    private String id;

    @Indexed(unique = true)
    private String code;

    private String name;
    private String functionalCurrency;
    private boolean allowNegativeStock;
    private boolean active;
    private int version;

    private AuditInfoDocument audit;
}
