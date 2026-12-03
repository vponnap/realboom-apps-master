package com.railcab.ims.location.persistence.jpa;

import java.math.BigDecimal;
import java.util.HashSet;
import java.util.Set;

import com.railcab.ims.common.persistence.jpa.AuditInfoEmbeddable;
import com.railcab.ims.enums.ImsEnums.HazmatClass;
import com.railcab.ims.enums.ImsEnums.LocationLevel;
import com.railcab.ims.enums.ImsEnums.LocationStatus;
import com.railcab.ims.enums.ImsEnums.LocationType;
import com.railcab.ims.enums.ImsEnums.MixingRule;
import com.railcab.ims.enums.ImsEnums.TemperatureBand;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * JPA-specific persistence shape for {@link com.railcab.ims.location.Location}.
 * Mapped to/from the domain class by {@code LocationJpaRepositoryAdapter}.
 */
@Entity
@Table(name = "locations",
        uniqueConstraints = @UniqueConstraint(name = "uq_locations_site_code", columnNames = { "site_id", "code" }))
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class LocationEntity {

    @Id
    @Column(length = 36)
    private String id;

    @Column(name = "site_id", nullable = false, length = 36)
    private String siteId;

    @Column(name = "parent_id", length = 36)
    private String parentId;

    @Column(nullable = false, length = 100)
    private String code;

    @Column(nullable = false, length = 200)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private LocationLevel level;

    @Enumerated(EnumType.STRING)
    @Column(name = "location_type", nullable = false, length = 20)
    private LocationType locationType;

    @Column(name = "pick_sequence")
    private Integer pickSequence;

    @Column(name = "capacity_weight", precision = 18, scale = 4)
    private BigDecimal capacityWeight;

    @Column(name = "capacity_volume", precision = 18, scale = 4)
    private BigDecimal capacityVolume;

    @Enumerated(EnumType.STRING)
    @Column(name = "mixing_rule", nullable = false, length = 30)
    private MixingRule mixingRule;

    @Enumerated(EnumType.STRING)
    @Column(name = "temperature_band", length = 20)
    private TemperatureBand temperatureBand;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "location_hazmat_allowed", joinColumns = @JoinColumn(name = "location_id"))
    @Enumerated(EnumType.STRING)
    @Column(name = "hazmat_class")
    @Builder.Default
    private Set<HazmatClass> hazmatAllowed = new HashSet<>();

    @Column(nullable = false)
    private boolean pickable;

    @Column(nullable = false)
    private boolean countable;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private LocationStatus status;

    @Column(name = "owning_entity_id", length = 36)
    private String owningEntityId;

    @Column(length = 64)
    private String timezone;

    @Column(nullable = false)
    private int version;

    @Embedded
    private AuditInfoEmbeddable audit;
}
