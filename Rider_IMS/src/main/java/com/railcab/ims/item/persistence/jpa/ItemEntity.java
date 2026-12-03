package com.railcab.ims.item.persistence.jpa;

import com.railcab.ims.common.persistence.jpa.AuditInfoEmbeddable;
import com.railcab.ims.enums.ImsEnums.HazmatClass;
import com.railcab.ims.enums.ImsEnums.ItemStatus;
import com.railcab.ims.enums.ImsEnums.ItemType;
import com.railcab.ims.enums.ImsEnums.TemperatureBand;
import com.railcab.ims.enums.ImsEnums.TrackingMode;

import jakarta.persistence.Column;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * JPA-specific persistence shape for {@link com.railcab.ims.item.Item}.
 * Mapped to/from the domain class by {@code ItemJpaRepositoryAdapter}.
 */
@Entity
@Table(name = "items", uniqueConstraints = @UniqueConstraint(name = "uq_items_sku", columnNames = "sku"))
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ItemEntity {

    @Id
    @Column(length = 36)
    private String id;

    @Column(nullable = false, length = 100)
    private String sku;

    @Column(length = 1000)
    private String description;

    @Enumerated(EnumType.STRING)
    @Column(name = "item_type", nullable = false, length = 20)
    private ItemType itemType;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private ItemStatus status;

    @Column(name = "base_uom", length = 20)
    private String baseUom;

    @Enumerated(EnumType.STRING)
    @Column(name = "tracking_mode", length = 20)
    private TrackingMode trackingMode;

    @Column(nullable = false)
    private boolean perishable;

    @Column(name = "shelf_life_days")
    private Integer shelfLifeDays;

    @Column(name = "category_id", length = 36)
    private String categoryId;

    @Enumerated(EnumType.STRING)
    @Column(name = "hazmat_class", length = 20)
    private HazmatClass hazmatClass;

    @Enumerated(EnumType.STRING)
    @Column(name = "temperature_band", length = 20)
    private TemperatureBand temperatureBand;

    @Column(nullable = false)
    private int version;

    @Embedded
    private AuditInfoEmbeddable audit;
}
