package com.rider.dispatchservice.driver.model;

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

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * One row per dispatch-lifecycle event for a (driver, ride) pair: OFFERED when a
 * driver is included in a batch offer, ACCEPTED/DECLINED on driver response, EXPIRED
 * when an offer times out unanswered. This is this service's audit trail and is also
 * used to validate accept/decline calls (was this driver actually offered this ride?)
 * and to drive the acceptance-rate EMA in DriverAcceptanceRateService.
 */
@Entity
@Table(name = "driver_ride_request_events")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DriverRideRequestEventEntity {

    @Id
    @Column(name = "id")
    private String id;

    @Column(name = "driver_id")
    private String driverId;

    @Column(name = "ride_id")
    private String rideId;

    @Column(name = "customer_id")
    private String customerId;

    @Enumerated(EnumType.STRING)
    @Column(name = "event_type")
    private RideRequestEventType eventType;

    @Column(name = "reason")
    private String reason;

    @Column(name = "pickup_location")
    private String pickupLocation;

    @Column(name = "drop_location")
    private String dropLocation;

    @Column(name = "distance_km")
    private Double distanceKm;

    /** Vehicle-type code (stored as it always was: the enum name, e.g. CAB_ECONOMY). */
    @Column(name = "vehicle_type")
    private String vehicleType;

    /** Fare of the offered ride (exact, NUMERIC(19,4) since V11); set together with {@link #fareAmountCurrency}. */
    @Column(name = "fare_amount", precision = 19, scale = 4)
    private BigDecimal fareAmount;

    /** ISO 4217 code of {@link #fareAmount}; null exactly when the amount is null (database check). */
    @Column(name = "fare_amount_currency", length = 3)
    private String fareAmountCurrency;

    /** Total of the offered ride (exact, NUMERIC(19,4) since V11); set together with {@link #totalAmountCurrency}. */
    @Column(name = "total_amount", precision = 19, scale = 4)
    private BigDecimal totalAmount;

    /** ISO 4217 code of {@link #totalAmount}; null exactly when the amount is null (database check). */
    @Column(name = "total_amount_currency", length = 3)
    private String totalAmountCurrency;

    @Column(name = "created_at")
    private LocalDateTime createdAt;

    /** Organization (tenant) this record belongs to; null for records created before organizations existed. */
    @Column(name = "tenant_id")
    private String tenantId;
}
