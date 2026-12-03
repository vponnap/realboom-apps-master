package com.railcab.ims.ledger;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

import com.railcab.ims.enums.ImsEnums.SystemBucket;

class MovementEndpointTest {

    @Test
    void systemBucketKeyIsStableForTheSameItem() {
        MovementEndpoint a = MovementEndpoint.system(SystemBucket.SUPPLIER, "item-1");
        MovementEndpoint b = MovementEndpoint.system(SystemBucket.SUPPLIER, "item-1");
        assertThat(a.bucketKey()).isEqualTo(b.bucketKey());
        assertThat(a.isSystem()).isTrue();
    }

    @Test
    void differentLotsProduceDifferentBucketKeys() {
        MovementEndpoint lotA = baseEndpoint().toBuilder().lot("LOT-A").build();
        MovementEndpoint lotB = baseEndpoint().toBuilder().lot("LOT-B").build();
        assertThat(lotA.bucketKey()).isNotEqualTo(lotB.bucketKey());
    }

    @Test
    void sameDimensionsProduceTheSameBucketKey() {
        assertThat(baseEndpoint().bucketKey()).isEqualTo(baseEndpoint().bucketKey());
    }

    private MovementEndpoint baseEndpoint() {
        return MovementEndpoint.builder()
                .legalEntityId("ent-1").siteId("site-1").locationId("loc-1").itemId("item-1")
                .build();
    }
}
