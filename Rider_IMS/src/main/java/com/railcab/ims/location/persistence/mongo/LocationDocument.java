package com.railcab.ims.location.persistence.mongo;

import java.math.BigDecimal;
import java.util.HashSet;
import java.util.Set;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.mapping.Document;

import com.railcab.ims.common.persistence.mongo.AuditInfoDocument;
import com.railcab.ims.enums.ImsEnums.HazmatClass;
import com.railcab.ims.enums.ImsEnums.LocationLevel;
import com.railcab.ims.enums.ImsEnums.LocationStatus;
import com.railcab.ims.enums.ImsEnums.LocationType;
import com.railcab.ims.enums.ImsEnums.MixingRule;
import com.railcab.ims.enums.ImsEnums.TemperatureBand;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * MongoDB-specific persistence shape for {@link com.railcab.ims.location.Location}.
 * Mapped to/from the domain class by {@code LocationMongoRepositoryAdapter}.
 */
@Document(collection = "locations")
@CompoundIndex(name = "ux_site_code", def = "{'siteId': 1, 'code': 1}", unique = true)
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class LocationDocument {

    @Id
    private String id;

    private String siteId;
    private String parentId;
    private String code;
    private String name;
    private LocationLevel level;
    private LocationType locationType;
    private Integer pickSequence;
    private BigDecimal capacityWeight;
    private BigDecimal capacityVolume;
    private MixingRule mixingRule;
    private TemperatureBand temperatureBand;

    @Builder.Default
    private Set<HazmatClass> hazmatAllowed = new HashSet<>();

    private boolean pickable;
    private boolean countable;
    private LocationStatus status;
    private String owningEntityId;
    private String timezone;
    private int version;

    private AuditInfoDocument audit;
}
