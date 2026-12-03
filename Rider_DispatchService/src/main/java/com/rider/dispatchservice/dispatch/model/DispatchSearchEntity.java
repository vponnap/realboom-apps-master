package com.rider.dispatchservice.dispatch.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * One row per ride being dispatched. It carries the search parameters so later rounds can run
 * without the original request, the round/radius progress, and doubles as the atomic
 * "who gets this ride" guard: the ride is claimed by a conditional ACTIVE to ASSIGNED update.
 */
@Entity
@Table(name = "dispatch_search")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DispatchSearchEntity {

    @Id
    @Column(name = "ride_id")
    private String rideId;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false)
    private DispatchSearchStatus status;

    @Column(name = "round_no", nullable = false)
    private int roundNo;

    @Column(name = "radius_index", nullable = false)
    private int radiusIndex;

    @Column(name = "requested_radius_km")
    private Double requestedRadiusKm;

    @Column(name = "pickup_lat")
    private Double pickupLat;

    @Column(name = "pickup_lng")
    private Double pickupLng;

    /** Vehicle-type code (stored as it always was: the enum name, e.g. CAB_ECONOMY). */
    @Column(name = "vehicle_type")
    private String vehicleType;

    @Column(name = "assigned_driver_id")
    private String assignedDriverId;

    @Column(name = "next_round_at")
    private LocalDateTime nextRoundAt;

    @Column(name = "started_at", nullable = false)
    private LocalDateTime startedAt;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    /** Organization (tenant) this record belongs to; null for records created before organizations existed. */
    @Column(name = "tenant_id")
    private String tenantId;

    /**
     * Operating-city code of the ride (Rider_ConfigService city master), used to read the city's dispatch settings;
     * null when the ride is in no known city, which means the organization/global values apply.
     */
    @Column(name = "city_code", length = 20)
    private String cityCode;
}
