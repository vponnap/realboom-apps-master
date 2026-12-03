package com.railcab.ims.ledger.persistence.jpa;

import java.math.BigDecimal;
import java.time.Instant;

import com.railcab.ims.enums.ImsEnums.BucketStatus;
import com.railcab.ims.enums.ImsEnums.OwnershipType;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * §2.3 on-hand projection. {@code bucketKey} (see {@code MovementEndpoint.bucketKey()}) is the
 * primary key — every write goes through the atomic upsert in
 * {@code StockBucketBalanceJpaRepositoryAdapter.applyDelta}, never a plain JPA save of a
 * previously-read instance (that would race under concurrent posting to the same bucket).
 */
@Entity
@Table(name = "stock_bucket_balances", indexes = {
        @Index(name = "ix_balances_item", columnList = "item_id"),
        @Index(name = "ix_balances_location", columnList = "location_id")
})
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class StockBucketBalanceEntity {

    @Id
    @Column(name = "bucket_key", length = 300)
    private String bucketKey;

    @Column(name = "legal_entity_id", length = 36)
    private String legalEntityId;
    @Column(name = "site_id", length = 36)
    private String siteId;
    @Column(name = "location_id", length = 36)
    private String locationId;
    @Column(name = "item_id", length = 36)
    private String itemId;
    @Column(length = 30)
    private String lot;
    @Column(length = 50)
    private String serial;
    @Enumerated(EnumType.STRING)
    @Column(length = 20)
    private OwnershipType ownership;
    @Enumerated(EnumType.STRING)
    @Column(length = 20)
    private BucketStatus status;

    @Column(nullable = false, precision = 18, scale = 6)
    private BigDecimal quantity;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;
}
