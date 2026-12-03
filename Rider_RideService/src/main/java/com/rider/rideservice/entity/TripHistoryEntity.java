package com.rider.rideservice.entity;

import com.fasterxml.jackson.annotation.JsonPropertyDescription;
import com.rider.rideservice.model.RideStatus;
import com.rider.rideservice.shared.Money;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EntityListeners;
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

/** Denormalized read-model row for `GET /rides/history` — one per completed/terminal ride. */
@Entity
@EntityListeners(AmountCurrencyEntityListener.class)
@Table(name = "trip_history")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TripHistoryEntity {

    @Id
    private String id;

    @JsonPropertyDescription("Assigned driver at completion time; may be null for rides that never got one.")
    @Column(name = "driver_id")
    private String driverId;

    @JsonPropertyDescription("Customer who took the ride.")
    @Column(name = "customer_id")
    private String customerId;

    @JsonPropertyDescription("FK back to the source ride_requests row — see RideService.syncTripHistory.")
    @Column(name = "ride_id")
    private String rideId;

    @JsonPropertyDescription("Human-readable pickup location.")
    @Column(name = "pickup_address")
    private String pickupAddress;

    @JsonPropertyDescription("Human-readable drop location.")
    @Column(name = "drop_address")
    private String dropAddress;

    @JsonPropertyDescription("Pickup point latitude.")
    @Column(name = "pickup_lat")
    private Double pickupLat;

    @JsonPropertyDescription("Pickup point longitude.")
    @Column(name = "pickup_lng")
    private Double pickupLng;

    @JsonPropertyDescription("Drop point latitude.")
    @Column(name = "drop_lat")
    private Double dropLat;

    @JsonPropertyDescription("Drop point longitude.")
    @Column(name = "drop_lng")
    private Double dropLng;

    @JsonPropertyDescription("Route distance for the trip.")
    @Column(name = "distance_km")
    private Double distanceKm;

    @Column(name = "vehicle_type")
    private String vehicleType;

    @JsonPropertyDescription("Fare actually charged, copied from the source ride at completion.")
    @Column(name = "final_fare", precision = 14, scale = 2)
    private BigDecimal finalFare;

    @JsonPropertyDescription("Currency (ISO 4217) of finalFare; null when finalFare is null (V20).")
    @Column(name = "final_fare_currency", length = Money.CURRENCY_CODE_LENGTH)
    private String finalFareCurrency;

    @JsonPropertyDescription("The source ride's status at the time this row was synced (usually RIDE_COMPLETED).")
    @Enumerated(EnumType.STRING)
    @Column(name = "status")
    private RideStatus status;

    @JsonPropertyDescription("Copied from the source ride's createdAt.")
    @Column(name = "timestamp")
    private LocalDateTime timestamp;

    @JsonPropertyDescription("When this history row was written.")
    @Column(name = "completed_at")
    private LocalDateTime completedAt;

    @JsonPropertyDescription("Organization (tenant) this trip history row belongs to; null for records created before organizations existed.")
    @Column(name = "tenant_id")
    private String tenantId;

    /** Records the fare in its currency when it has one, else in {@code defaultCurrency}; none without a fare. */
    public void recordAmountsIn(String defaultCurrency) {
        finalFareCurrency = Money.currencyOf(finalFare, Money.firstSet(finalFareCurrency, defaultCurrency));
    }
}
