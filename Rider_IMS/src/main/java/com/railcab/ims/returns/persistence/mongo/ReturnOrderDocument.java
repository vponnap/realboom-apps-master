package com.railcab.ims.returns.persistence.mongo;

import java.math.BigDecimal;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

import com.railcab.ims.common.persistence.mongo.AuditInfoDocument;
import com.railcab.ims.enums.ImsEnums.ReturnDisposition;
import com.railcab.ims.enums.ImsEnums.ReturnGrade;
import com.railcab.ims.enums.ImsEnums.ReturnState;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * MongoDB-specific persistence shape for {@link com.railcab.ims.returns.ReturnOrder}.
 * Mapped to/from the domain class by {@code ReturnOrderMongoRepositoryAdapter}.
 */
@Document(collection = "return_orders")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ReturnOrderDocument {

    @Id
    private String id;

    private String originalMovementSetId;

    private String legalEntityId;
    private String siteId;
    private String itemId;
    private BigDecimal quantity;
    private String lot;
    private String serial;

    private String customerRef;
    private String reasonCode;

    private ReturnState state;

    private String authorisedBy;

    private BigDecimal receivedQuantity;
    private String holdingLocationId;

    private ReturnGrade grade;
    private String gradedBy;

    private ReturnDisposition disposition;
    private String dispositionedBy;
    private String dispositionReason;
    private String dispositionMovementSetId;

    private boolean creditTriggered;

    private int version;

    private AuditInfoDocument audit;
}
