package com.railcab.ims.counting.persistence.mongo;

import java.math.BigDecimal;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

import com.railcab.ims.common.persistence.mongo.AuditInfoDocument;
import com.railcab.ims.enums.ImsEnums.CountState;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * MongoDB-specific persistence shape for {@link com.railcab.ims.counting.CountDocument}. Named
 * {@code CountDocumentMongo} (rather than {@code CountDocument}) to avoid a same-simple-name
 * collision with the domain class in the parent {@code com.railcab.ims.counting} package — both
 * are imported side by side in {@code CountMongoRepositoryAdapter}.
 * Mapped to/from the domain class by {@code CountMongoRepositoryAdapter}.
 */
@Document(collection = "counts")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CountDocumentMongo {

    @Id
    private String id;

    private String legalEntityId;
    private String siteId;
    private String locationId;
    private String itemId;

    private CountState state;

    private String assignedTo;
    private String countedBy;
    private BigDecimal countedQuantity;
    private BigDecimal expectedQuantityAtSubmit;
    private BigDecimal variance;
    private String rootCauseCode;
    private String approvedBy;
    private String movementSetId;

    private int version;

    private AuditInfoDocument audit;
}
