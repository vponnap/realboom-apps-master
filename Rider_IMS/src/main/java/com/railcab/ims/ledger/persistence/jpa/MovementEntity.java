package com.railcab.ims.ledger.persistence.jpa;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

import com.railcab.ims.enums.ImsEnums.BucketStatus;
import com.railcab.ims.enums.ImsEnums.OwnershipType;
import com.railcab.ims.enums.ImsEnums.SystemBucket;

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
 * §4.4 movement row. Flattened source_/dest_ columns (no @Embeddable) rather than a shared
 * embeddable type, so each side's {@code bucket_key} can be denormalized and indexed independently
 * for {@code findByBucketKey} (stock-enquiry drill-down, §8.3) without needing an OR across
 * embedded-attribute paths.
 *
 * <p>No setters that would allow re-saving a mutated row are used by
 * {@code MovementJpaRepositoryAdapter} — it only ever calls {@code save} on a brand-new entity
 * (insert), matching BR-001 ("a posted movement is never updated or deleted").
 */
@Entity
@Table(name = "movements", indexes = {
        @Index(name = "ix_movements_set", columnList = "movement_set_id"),
        @Index(name = "ix_movements_source_bucket", columnList = "source_bucket_key"),
        @Index(name = "ix_movements_dest_bucket", columnList = "dest_bucket_key"),
        @Index(name = "ix_movements_source_item", columnList = "source_item_id"),
        @Index(name = "ix_movements_dest_item", columnList = "dest_item_id")
})
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class MovementEntity {

    @Id
    @Column(length = 26)
    private String id;

    @Column(name = "movement_set_id", nullable = false, length = 36)
    private String movementSetId;

    @Column(name = "posted_at", nullable = false)
    private Instant postedAt;

    @Column(name = "effective_date", nullable = false)
    private LocalDate effectiveDate;

    @Enumerated(EnumType.STRING)
    @Column(name = "source_system_bucket", length = 20)
    private SystemBucket sourceSystemBucket;
    @Column(name = "source_legal_entity_id", length = 36)
    private String sourceLegalEntityId;
    @Column(name = "source_site_id", length = 36)
    private String sourceSiteId;
    @Column(name = "source_location_id", length = 36)
    private String sourceLocationId;
    @Column(name = "source_item_id", length = 36)
    private String sourceItemId;
    @Column(name = "source_lot", length = 30)
    private String sourceLot;
    @Column(name = "source_serial", length = 50)
    private String sourceSerial;
    @Enumerated(EnumType.STRING)
    @Column(name = "source_ownership", length = 20)
    private OwnershipType sourceOwnership;
    @Enumerated(EnumType.STRING)
    @Column(name = "source_status", length = 20)
    private BucketStatus sourceStatus;
    @Column(name = "source_bucket_key", length = 300)
    private String sourceBucketKey;

    @Enumerated(EnumType.STRING)
    @Column(name = "dest_system_bucket", length = 20)
    private SystemBucket destSystemBucket;
    @Column(name = "dest_legal_entity_id", length = 36)
    private String destLegalEntityId;
    @Column(name = "dest_site_id", length = 36)
    private String destSiteId;
    @Column(name = "dest_location_id", length = 36)
    private String destLocationId;
    @Column(name = "dest_item_id", length = 36)
    private String destItemId;
    @Column(name = "dest_lot", length = 30)
    private String destLot;
    @Column(name = "dest_serial", length = 50)
    private String destSerial;
    @Enumerated(EnumType.STRING)
    @Column(name = "dest_ownership", length = 20)
    private OwnershipType destOwnership;
    @Enumerated(EnumType.STRING)
    @Column(name = "dest_status", length = 20)
    private BucketStatus destStatus;
    @Column(name = "dest_bucket_key", length = 300)
    private String destBucketKey;

    @Column(nullable = false, precision = 18, scale = 6)
    private BigDecimal quantity;

    @Column(name = "reason_code", nullable = false, length = 30)
    private String reasonCode;

    @Column(name = "document_ref", length = 60)
    private String documentRef;

    @Column(name = "unit_cost", precision = 18, scale = 4)
    private BigDecimal unitCost;

    @Column(length = 3)
    private String currency;

    @Column(name = "actor_id", nullable = false, length = 100)
    private String actorId;

    @Column(name = "device_id", length = 100)
    private String deviceId;

    @Column(name = "reversal_of", length = 26)
    private String reversalOf;
}
