package com.rider.pricingservice.dto;



import com.rider.pricingservice.domain.AmountCurrency;
import com.rider.pricingservice.shared.money.Money;
import java.math.BigDecimal;
import com.rider.pricingservice.domain.GeoZoneEntity;

import java.time.Instant;
import java.util.List;

/** A geo zone with its fare overrides, service-area fields and manual surge, as the zone APIs return it. */
public record GeoZoneResponse(
        String id,
        String name,
        String city,
        List<double[]> polygonCoordinates,
        Money baseFareOverride,
        BigDecimal perKmOverride,
        boolean active,
        Instant createdAt,
        Instant updatedAt,
        String zoneType,
        Money pickupFee,
        Money dropFee,
        List<String> vehicleTypes,
        boolean pickupAllowed,
        int priority,
        boolean queueEnabled,
        BigDecimal surgeMultiplier,
        Instant surgeExpiresAt,
        String surgeSetBy
) {
    /** The zone as the APIs return it; each amount in its stored currency, else {@code defaultCurrency}. */
    public static GeoZoneResponse from(GeoZoneEntity e, String defaultCurrency) {
        return new GeoZoneResponse(e.getId(), e.getName(), e.getCity(), e.getPolygonCoordinates(),
                Money.ofNullable(e.getBaseFareOverride(), AmountCurrency.firstSet(e.getBaseFareOverrideCurrency(), defaultCurrency)),
                e.getPerKmOverride(), e.isActive(), e.getCreatedAt(), e.getUpdatedAt(),
                e.getZoneType() == null ? null : e.getZoneType().name(),
                Money.ofNullable(e.getPickupFee(), AmountCurrency.firstSet(e.getPickupFeeCurrency(), defaultCurrency)),
                Money.ofNullable(e.getDropFee(), AmountCurrency.firstSet(e.getDropFeeCurrency(), defaultCurrency)),
                e.getVehicleTypes() == null ? List.of() : List.copyOf(e.getVehicleTypes()),
                e.isPickupAllowed(), e.getPriority(), e.isQueueEnabled(),
                e.getSurgeMultiplier(), e.getSurgeExpiresAt(), e.getSurgeSetBy());
    }
}
