package com.railcab.ims.transfer.persistence.mongo;

import java.math.BigDecimal;
import java.time.Instant;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

import com.railcab.ims.common.persistence.mongo.AuditInfoDocument;
import com.railcab.ims.enums.ImsEnums.TransferPriceMethod;
import com.railcab.ims.enums.ImsEnums.TransferState;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * MongoDB-specific persistence shape for {@link com.railcab.ims.transfer.TransferOrder}.
 * Mapped to/from the domain class by {@code TransferOrderMongoRepositoryAdapter}.
 */
@Document(collection = "transfer_orders")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TransferOrderDocument {

    @Id
    private String id;

    private String sourceEntityId;
    private String sourceSiteId;
    private String sourceLocationId;

    private String destEntityId;
    private String destSiteId;
    private String destLocationId;

    private String itemId;
    private BigDecimal quantity;
    private String lot;
    private String serial;

    private TransferState state;

    private TransferPriceMethod priceMethod;
    private BigDecimal transferPrice;
    private String currency;
    private BigDecimal fxRate;

    private Instant despatchedAt;
    private Instant receivedAt;
    private String despatchMovementSetId;
    private String receiptMovementSetId;

    private BigDecimal actualReceivedQuantity;
    private boolean discrepancyNoted;

    private int version;

    private AuditInfoDocument audit;
}
