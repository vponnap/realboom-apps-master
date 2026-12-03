package com.rider.admin.ride.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Builder;
import lombok.Data;

import com.rider.admin.shared.money.Money;
import java.time.LocalDateTime;

@Data
@Builder
public class BookingRideView {
    @JsonProperty("id")
    private String rideId;

    private Person user;
    private Person driver;

    private String userId;
    private String driverId;

    @JsonProperty("pickupAddress")
    private String pickupLocation;

    @JsonProperty("dropAddress")
    private String dropLocation;

    private Double pickupLat;
    private Double pickupLng;
    private Double dropLat;
    private Double dropLng;
    private Double distanceKm;
    private Double durationMin;
    private String vehicleType;
    private String vehicleNumber;
    private String vehicleModel;

    @JsonProperty("baseFare")
    private Money fareAmount;

    private Money tipAmount;

    @JsonProperty("totalFare")
    private Money totalAmount;

    private String status;
    private Boolean otpVerified;

    private LocalDateTime createdAt;
    private LocalDateTime startedAt;
    private LocalDateTime completedAt;
    private LocalDateTime cancelledAt;

    @JsonProperty("cancelReason")
    private String cancellationReason;

    private Money cancellationFee;

    private Boolean fareOverridden;
    private Money overriddenFare;
    private String overrideReason;

    private String source;

    private LocalDateTime scheduledAt;
    private String pnrNumber;
    private String trainNumber;
    private String arrivalStation;
    private String notes;

    @Data
    @Builder
    public static class Person {
        private String id;
        private String name;
        private String phone;
        private String email;
        private String vehicleNumber;
        private String vehicleModel;
    }
}
