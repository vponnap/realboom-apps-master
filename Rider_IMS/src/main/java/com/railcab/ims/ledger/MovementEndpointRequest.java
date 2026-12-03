package com.railcab.ims.ledger;

import com.railcab.ims.enums.ImsEnums.BucketStatus;
import com.railcab.ims.enums.ImsEnums.OwnershipType;
import com.railcab.ims.enums.ImsEnums.SystemBucket;

/** §9.3 movement endpoint shape — either {@code {"system": "SUPPLIER"}} or a full location-based bucket. */
public record MovementEndpointRequest(SystemBucket system, String legalEntityId, String siteId, String locationId,
        String itemId, String lot, String serial, OwnershipType ownership, BucketStatus status) {
}
