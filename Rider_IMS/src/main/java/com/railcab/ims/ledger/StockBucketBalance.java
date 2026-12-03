package com.railcab.ims.ledger;

import java.math.BigDecimal;
import java.time.Instant;

import com.railcab.ims.enums.ImsEnums.BucketStatus;
import com.railcab.ims.enums.ImsEnums.OwnershipType;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * §2.3 on-hand projection: "materialised for read performance and reconcilable to the ledger at
 * any point in time." Never written directly by application code — only ever the result of
 * {@code StockBucketBalanceRepository.applyDelta}, invoked in the same transaction as the
 * {@link Movement} insert it corresponds to, so it always stays reconcilable to the ledger.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class StockBucketBalance {
    private String bucketKey;
    private String legalEntityId;
    private String siteId;
    private String locationId;
    private String itemId;
    private String lot;
    private String serial;
    private OwnershipType ownership;
    private BucketStatus status;
    private BigDecimal quantity;
    private Instant updatedAt;
}
