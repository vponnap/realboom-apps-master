package com.railcab.ims.traceability.persistence.mongo;

import java.time.LocalDate;
import java.util.HashSet;
import java.util.Set;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

import com.railcab.ims.common.persistence.mongo.AuditInfoDocument;
import com.railcab.ims.enums.ImsEnums.LotQualityStatus;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * MongoDB-specific persistence shape for {@link com.railcab.ims.traceability.Lot}.
 * Mapped to/from the domain class by {@code LotMongoRepositoryAdapter}.
 */
@Document(collection = "lots")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class LotDocument {

    @Id
    private String id;

    private String itemId;
    private String lotNumber;

    private LocalDate manufactureDate;
    private LocalDate expiryDate;

    private LotQualityStatus qualityStatus;

    private String supplierLot;
    private String coaDocumentRef;

    @Builder.Default
    private Set<String> parentLotIds = new HashSet<>();

    private String recallId;

    private int version;

    private AuditInfoDocument audit;
}
