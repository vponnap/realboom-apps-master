package com.railcab.ims.ledger.persistence.mongo;

import java.math.BigDecimal;
import java.time.Instant;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

import com.railcab.ims.enums.ImsEnums.BucketStatus;
import com.railcab.ims.enums.ImsEnums.OwnershipType;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Document(collection = "stock_bucket_balances")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class StockBucketBalanceDocument {

    @Id
    private String bucketKey;

    private String legalEntityId;
    private String siteId;
    @Indexed
    private String locationId;
    @Indexed
    private String itemId;
    private String lot;
    private String serial;
    private OwnershipType ownership;
    private BucketStatus status;
    private BigDecimal quantity;
    private Instant updatedAt;
}
