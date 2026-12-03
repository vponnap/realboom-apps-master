package com.railcab.ims.receiving.persistence.mongo;

import java.util.List;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

import com.railcab.ims.common.persistence.mongo.AuditInfoDocument;
import com.railcab.ims.enums.ImsEnums.ReceiptSourceType;
import com.railcab.ims.enums.ImsEnums.ReceiptState;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * MongoDB-specific persistence shape for {@link com.railcab.ims.receiving.ReceiptDocument} (the
 * domain aggregate). Named identically to its domain counterpart but lives in this distinct
 * {@code persistence.mongo} package, so callers must fully-qualify or alias one of the two —
 * {@code ReceiptMongoRepositoryAdapter} imports the domain type plainly and fully-qualifies this
 * one. Mapped to/from the domain class by {@code ReceiptMongoRepositoryAdapter}.
 */
@Document(collection = "receipts")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ReceiptDocument {

    @Id
    private String id;

    private String reference;
    private ReceiptSourceType sourceType;
    private String sourceRef;
    private String legalEntityId;
    private String siteId;
    private String supplierRef;
    private String blindReason;
    private String blindApprover;
    private ReceiptState state;
    private List<ReceiptLineDocument> lines;
    private String movementSetId;
    private int version;

    private AuditInfoDocument audit;
}
