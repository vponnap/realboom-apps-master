package com.rider.pricingservice.dto;


import com.rider.pricingservice.shared.money.Money;
import com.fasterxml.jackson.annotation.JsonFormat;
import java.math.BigDecimal;
import lombok.Data;

import java.util.List;

/**
 * Create / update body for the geo-zone API. {@code active} defaults to true on create. The service-area fields
 * ({@code zoneType} .. {@code queueEnabled}) are optional: on create a missing field takes the column default (OTHER,
 * no fees, every vehicle type, pickups allowed, priority 0, no queue); on update a missing field keeps its value. The
 * manual surge is not set here but through the internal zone-surge endpoints.
 */
@Data
public class GeoZoneRequest {
    private String name;
    private String city;
    /** [[lat, lng], ...] -- at least 3 points. */
    private List<double[]> polygonCoordinates;
    /** Flat amount {code, value}; perKmOverride stays a plain number (money per km). */
    private Money baseFareOverride;
    private BigDecimal perKmOverride;
    private Boolean active;

    /** AIRPORT, RAILWAY_STATION, BUS_STAND, MALL, HIGH_DEMAND, RESTRICTED or OTHER. */
    private String zoneType;
    /** Fixed amount added when the pickup is inside the zone, 0..10000. */
    private Money pickupFee;
    /** Fixed amount added when the drop is inside the zone, 0..10000. */
    private Money dropFee;
    /** Vehicle types the zone applies to (empty = every type); a single comma list string is accepted too. */
    @JsonFormat(with = JsonFormat.Feature.ACCEPT_SINGLE_VALUE_AS_ARRAY)
    private List<String> vehicleTypes;
    /** False = no pickups inside the zone. */
    private Boolean pickupAllowed;
    /** 0..1000; the highest wins when zones overlap. */
    private Integer priority;
    /** Airport-style driver queue inside the zone. */
    private Boolean queueEnabled;
}
