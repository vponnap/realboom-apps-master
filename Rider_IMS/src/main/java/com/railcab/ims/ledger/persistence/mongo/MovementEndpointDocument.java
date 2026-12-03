package com.railcab.ims.ledger.persistence.mongo;

import com.railcab.ims.enums.ImsEnums.BucketStatus;
import com.railcab.ims.enums.ImsEnums.OwnershipType;
import com.railcab.ims.enums.ImsEnums.SystemBucket;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Nested Mongo shape for one side of a movement — mirrors {@code MovementEndpoint} field-for-field. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class MovementEndpointDocument {
    private SystemBucket systemBucket;
    private String legalEntityId;
    private String siteId;
    private String locationId;
    private String itemId;
    private String lot;
    private String serial;
    private OwnershipType ownership;
    private BucketStatus status;
    private String bucketKey;
}
