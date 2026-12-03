package com.railcab.ims.ledger;

import com.railcab.ims.enums.ImsEnums.BucketStatus;
import com.railcab.ims.enums.ImsEnums.OwnershipType;
import com.railcab.ims.enums.ImsEnums.SystemBucket;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * One side (source or destination) of a {@link Movement} — either a {@link SystemBucket} sentinel
 * (SUPPLIER/ADJUSTMENT/SCRAP/CUSTOMER, §2.3: "so the ledger always balances") or a real,
 * location-based stock bucket, the unique tuple of entity/site/location/item/lot/serial/ownership/
 * status (§2.3 "stock bucket").
 */
@Data
@Builder(toBuilder = true)
@NoArgsConstructor
@AllArgsConstructor
public class MovementEndpoint {

    /** Non-null exactly when this endpoint is a system bucket. */
    private SystemBucket systemBucket;

    private String legalEntityId;
    private String siteId;
    private String locationId;
    private String itemId;
    private String lot;
    private String serial;

    @Builder.Default
    private OwnershipType ownership = OwnershipType.OWNED;

    @Builder.Default
    private BucketStatus status = BucketStatus.UNRESTRICTED;

    public static MovementEndpoint system(SystemBucket bucket, String itemId) {
        return MovementEndpoint.builder().systemBucket(bucket).itemId(itemId).build();
    }

    public boolean isSystem() {
        return systemBucket != null;
    }

    /** Canonical, deterministic key used as the primary key of the on-hand projection (§2.3 "stock bucket"). */
    public String bucketKey() {
        if (isSystem()) {
            return "SYS|" + systemBucket.name() + "|" + itemId;
        }
        return String.join("|",
                nullToEmpty(legalEntityId), nullToEmpty(siteId), nullToEmpty(locationId), nullToEmpty(itemId),
                nullToEmpty(lot), nullToEmpty(serial), ownership.name(), status.name());
    }

    private static String nullToEmpty(String value) {
        return value == null ? "" : value;
    }
}
