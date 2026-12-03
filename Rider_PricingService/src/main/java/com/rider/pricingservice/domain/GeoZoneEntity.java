package com.rider.pricingservice.domain;

import java.math.BigDecimal;
import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.EntityListeners;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Data;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/**
 * A zone drawn on the map in the admin console's Fare Engine, with the fare overrides that apply
 * inside it, its fees, rules and manual surge. Table: {@code geo_zones} (V3, V7 migrations).
 */
@Entity
@EntityListeners(AmountCurrencyEntityListener.class)
@Table(name = "geo_zones")
@Data
public class GeoZoneEntity {

    @Id
    private String id;

    @Column(nullable = false)
    private String name;

    private String city;

    /** [[lat, lng], ...] -- at least 3 points. */
    @Convert(converter = PolygonCoordinatesConverter.class)
    @Column(name = "polygon_coordinates", nullable = false, columnDefinition = "TEXT")
    private List<double[]> polygonCoordinates = new ArrayList<>();

    @Column(name = "base_fare_override", nullable = false, precision = 14, scale = 2)
    private BigDecimal baseFareOverride = BigDecimal.ZERO;

    /** Null means "no per-km override: use the vehicle's own rate". */
    @Column(name = "per_km_override", precision = 14, scale = 4)
    private BigDecimal perKmOverride;

    /** Organization that owns this row; null = shared by every organization (V5 migration). */
    @Column(name = "tenant_id")
    private String tenantId;

    @Column(nullable = false)
    private boolean active = true;

    /** Kind of zone (V7 migration). */
    @Enumerated(EnumType.STRING)
    @Column(name = "zone_type", nullable = false, length = 30)
    private ZoneType zoneType = ZoneType.OTHER;

    /** Fixed amount added when the pickup is inside the zone (not surged). */
    @Column(name = "pickup_fee", nullable = false, precision = 12, scale = 2)
    private BigDecimal pickupFee = BigDecimal.ZERO;

    /** Fixed amount added when the drop is inside the zone (not surged). */
    @Column(name = "drop_fee", nullable = false, precision = 12, scale = 2)
    private BigDecimal dropFee = BigDecimal.ZERO;

    /** Vehicle types (enum names) the zone applies to; empty = every type. */
    @Convert(converter = VehicleTypeListConverter.class)
    @Column(name = "vehicle_types", columnDefinition = "TEXT")
    private List<String> vehicleTypes = new ArrayList<>();

    /** False = no pickups inside the zone (restricted area). */
    @Column(name = "pickup_allowed", nullable = false)
    private boolean pickupAllowed = true;

    /** Highest priority wins when zones overlap. */
    @Column(nullable = false)
    private int priority;

    /** Airport-style driver queue inside the zone (read by Rider_DispatchService). */
    @Column(name = "queue_enabled", nullable = false)
    private boolean queueEnabled;

    /** Manual zone surge multiplier; null = none. */
    @Column(name = "surge_multiplier", precision = 6, scale = 2)
    private BigDecimal surgeMultiplier;

    /** When the manual surge stops applying (UTC); null = until cleared. */
    @Column(name = "surge_expires_at")
    private Instant surgeExpiresAt;

    /** Admin that set the manual surge. */
    @Column(name = "surge_set_by", length = PricingConstants.SURGE_SET_BY_MAX_LENGTH)
    private String surgeSetBy;

    /** Currency of {@code baseFareOverride} (V8). */
    @Column(name = "base_fare_override_currency", length = PricingConstants.CURRENCY_CODE_LENGTH)
    private String baseFareOverrideCurrency;

    /** Currency of {@code perKmOverride}; null when there is no override (V8). */
    @Column(name = "per_km_override_currency", length = PricingConstants.CURRENCY_CODE_LENGTH)
    private String perKmOverrideCurrency;

    /** Currency of {@code pickupFee} (V8). */
    @Column(name = "pickup_fee_currency", length = PricingConstants.CURRENCY_CODE_LENGTH)
    private String pickupFeeCurrency;

    /** Currency of {@code dropFee} (V8). */
    @Column(name = "drop_fee_currency", length = PricingConstants.CURRENCY_CODE_LENGTH)
    private String dropFeeCurrency;

    /**
     * Records every amount of the zone in one currency: the one the zone is already stored in, else {@code defaultCurrency}
     * (an amount that is not set gets none).
     */
    public void recordAmountsIn(String defaultCurrency) {
        String currency = AmountCurrency.firstSet(baseFareOverrideCurrency, defaultCurrency);
        baseFareOverrideCurrency = AmountCurrency.of(baseFareOverride, currency);
        perKmOverrideCurrency = AmountCurrency.of(perKmOverride, currency);
        pickupFeeCurrency = AmountCurrency.of(pickupFee, currency);
        dropFeeCurrency = AmountCurrency.of(dropFee, currency);
    }

    /** True when a manual surge is set and has not expired at {@code now}. */
    public boolean hasActiveSurge(Instant now) {
        return surgeMultiplier != null && (surgeExpiresAt == null || surgeExpiresAt.isAfter(now));
    }

    /** True when pickups may start inside the zone (allowed and not a RESTRICTED zone). */
    public boolean allowsPickup() {
        return pickupAllowed && zoneType != ZoneType.RESTRICTED;
    }

    /** True when the zone applies to {@code vehicleType} (an empty list applies to every type). */
    public boolean appliesTo(String vehicleType) {
        return vehicleTypes == null || vehicleTypes.isEmpty()
                || (vehicleType != null && vehicleTypes.stream().anyMatch(v -> v.equalsIgnoreCase(vehicleType)));
    }

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;
}
