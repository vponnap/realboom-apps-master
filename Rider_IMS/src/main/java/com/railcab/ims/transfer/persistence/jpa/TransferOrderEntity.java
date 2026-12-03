package com.railcab.ims.transfer.persistence.jpa;

import java.math.BigDecimal;
import java.time.Instant;

import com.railcab.ims.common.persistence.jpa.AuditInfoEmbeddable;
import com.railcab.ims.enums.ImsEnums.TransferPriceMethod;
import com.railcab.ims.enums.ImsEnums.TransferState;

import jakarta.persistence.Column;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * JPA-specific persistence shape for {@link com.railcab.ims.transfer.TransferOrder}.
 * Mapped to/from the domain class by {@code TransferOrderJpaRepositoryAdapter}.
 */
@Entity
@Table(name = "transfer_orders")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TransferOrderEntity {

    @Id
    @Column(length = 36)
    private String id;

    @Column(name = "source_entity_id", length = 36)
    private String sourceEntityId;

    @Column(name = "source_site_id", nullable = false, length = 36)
    private String sourceSiteId;

    @Column(name = "source_location_id", nullable = false, length = 36)
    private String sourceLocationId;

    @Column(name = "dest_entity_id", length = 36)
    private String destEntityId;

    @Column(name = "dest_site_id", nullable = false, length = 36)
    private String destSiteId;

    @Column(name = "dest_location_id", length = 36)
    private String destLocationId;

    @Column(name = "item_id", nullable = false, length = 36)
    private String itemId;

    @Column(nullable = false, precision = 18, scale = 6)
    private BigDecimal quantity;

    @Column(length = 30)
    private String lot;

    @Column(length = 50)
    private String serial;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private TransferState state;

    @Enumerated(EnumType.STRING)
    @Column(name = "price_method", nullable = false, length = 20)
    private TransferPriceMethod priceMethod;

    @Column(name = "transfer_price", precision = 18, scale = 4)
    private BigDecimal transferPrice;

    @Column(length = 3)
    private String currency;

    @Column(name = "fx_rate", precision = 18, scale = 6)
    private BigDecimal fxRate;

    @Column(name = "despatched_at")
    private Instant despatchedAt;

    @Column(name = "received_at")
    private Instant receivedAt;

    @Column(name = "despatch_movement_set_id", length = 36)
    private String despatchMovementSetId;

    @Column(name = "receipt_movement_set_id", length = 36)
    private String receiptMovementSetId;

    @Column(name = "actual_received_quantity", precision = 18, scale = 6)
    private BigDecimal actualReceivedQuantity;

    @Column(name = "discrepancy_noted", nullable = false)
    private boolean discrepancyNoted;

    @Column(nullable = false)
    private int version;

    @Embedded
    private AuditInfoEmbeddable audit;
}
