package com.railcab.ims.item.persistence.mongo;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

import com.railcab.ims.common.persistence.mongo.AuditInfoDocument;
import com.railcab.ims.enums.ImsEnums.HazmatClass;
import com.railcab.ims.enums.ImsEnums.ItemStatus;
import com.railcab.ims.enums.ImsEnums.ItemType;
import com.railcab.ims.enums.ImsEnums.TemperatureBand;
import com.railcab.ims.enums.ImsEnums.TrackingMode;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * MongoDB-specific persistence shape for {@link com.railcab.ims.item.Item}.
 * Mapped to/from the domain class by {@code ItemMongoRepositoryAdapter}.
 */
@Document(collection = "items")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ItemDocument {

    @Id
    private String id;

    @Indexed(unique = true)
    private String sku;

    private String description;
    private ItemType itemType;
    private ItemStatus status;
    private String baseUom;
    private TrackingMode trackingMode;
    private boolean perishable;
    private Integer shelfLifeDays;
    private String categoryId;
    private HazmatClass hazmatClass;
    private TemperatureBand temperatureBand;
    private int version;

    private AuditInfoDocument audit;
}
