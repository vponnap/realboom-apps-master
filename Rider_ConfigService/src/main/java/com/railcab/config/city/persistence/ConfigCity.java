package com.railcab.config.city.persistence;

import java.math.BigDecimal;
import java.time.Instant;

import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

import com.railcab.config.city.model.CityServiceStatus;
import com.railcab.config.city.model.CityTier;

/** City master row (table {@code config_city}); {@link #code} is upper case and unique per organization (and among the shared cities). */
@Entity
@Table(name = "config_city")
@Getter
@Setter
public class ConfigCity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Organization that owns this row; null = shared by every organization (V3 migration). */
    @Column(name = "tenant_id", length = 64)
    private String tenantId;

    @Column(name = "code", nullable = false, length = 20)
    private String code;

    @Column(name = "name", nullable = false, length = 100)
    private String name;

    /** IANA zone id, e.g. Asia/Kolkata. */
    @Column(name = "timezone", nullable = false, length = 60)
    private String timezone;

    @Column(name = "active", nullable = false)
    private boolean active = true;

    /** Size class (V11); null when not set. */
    @Enumerated(EnumType.STRING)
    @Column(name = "tier", length = 20)
    private CityTier tier;

    /** Map centre; also the centre of the fallback circle. Both or neither are set. */
    @Column(name = "center_lat", precision = 9, scale = 6)
    private BigDecimal centerLat;

    @Column(name = "center_lng", precision = 9, scale = 6)
    private BigDecimal centerLng;

    /** Radius of the fallback circle around the centre, used when no boundary is drawn. */
    @Column(name = "service_radius_km", precision = 6, scale = 2)
    private BigDecimal serviceRadiusKm;

    /** Service-area polygon as JSON {@code [[lat,lng],...]}; null when none is drawn. */
    @Column(name = "boundary", columnDefinition = "text")
    private String boundary;

    /** Whether the city takes bookings (V11, default LIVE). */
    @Enumerated(EnumType.STRING)
    @Column(name = "service_status", nullable = false, length = 20)
    private CityServiceStatus serviceStatus = CityServiceStatus.LIVE;

    /** Optional Rider_FranchiseService location id (CITY/TOWN) this operating city corresponds to. */
    @Column(name = "location_id", length = 64)
    private String locationId;

    @Column(name = "created_by", length = 64)
    private String createdBy;

    @Column(name = "updated_by", length = 64)
    private String updatedBy;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;
}
