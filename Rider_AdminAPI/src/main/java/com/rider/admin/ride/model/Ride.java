package com.rider.admin.ride.model;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.rider.admin.shared.money.AmountCurrency;
import com.rider.admin.shared.money.CurrencyStamped;
import java.math.BigDecimal;
import org.springframework.data.mongodb.core.mapping.FieldType;
import com.rider.admin.shared.enums.RideStatus;
import com.rider.admin.shared.enums.VehicleType;
import lombok.Data;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.LastModifiedDate;
import com.rider.admin.shared.persistence.DocumentTable;
import org.springframework.data.mongodb.core.mapping.Document;
import org.springframework.data.mongodb.core.mapping.Field;

import java.time.Instant;
import java.util.List;
import java.util.Map;

@Data
@Document(collection = "ride_requests")
@DocumentTable("ride_requests")
public class Ride implements CurrencyStamped {

    @Id
    private String id;

    private String userId;
    private String driverId;
    private String vehicleId;
    private String vehicleType;
    private RideStatus status;

    // Location
    private double pickupLat;
    private double pickupLng;
    @Field("pickupLocation")
    private String pickupAddress;
    private double dropLat;
    private double dropLng;
    @Field("dropLocation")
    private String dropAddress;
    private double distanceKm;
    private String polyline;

    // Payment
    private String paymentMethod;
    private String paymentStatus;

    // Fare
    @Field(value = "fareAmount", targetType = FieldType.DECIMAL128)
    private BigDecimal baseFare;
    /** Currency (ISO 4217) of {@code baseFare} (stored as fareAmountCurrency); absent on documents written before it existed (read as INR). */
    @JsonIgnore
    @Field("fareAmountCurrency")
    private String baseFareCurrency;
    @Field(value = "totalAmount", targetType = FieldType.DECIMAL128)
    private BigDecimal totalFare;
    /** Currency (ISO 4217) of {@code totalFare} (stored as totalAmountCurrency); absent on documents written before it existed (read as INR). */
    @JsonIgnore
    @Field("totalAmountCurrency")
    private String totalFareCurrency;
    @Field(targetType = FieldType.DECIMAL128)
    private BigDecimal tipAmount;
    /** Currency (ISO 4217) of {@code tipAmount}; absent on documents written before it existed (read as INR). */
    @JsonIgnore
    private String tipAmountCurrency;
    private double surgeMultiplier = 1.0;
    private boolean fareOverridden = false;
    @Field(targetType = FieldType.DECIMAL128)
    private BigDecimal overriddenFare;
    /** Currency (ISO 4217) of {@code overriddenFare}; absent on documents written before it existed (read as INR). */
    @JsonIgnore
    private String overriddenFareCurrency;
    private String overrideReason;
    private String overriddenBy;

    // Cancellation
    private String cancelReason;
    private String cancelledBy;

    // Timeline events
    private List<Map<String, Object>> timeline;

    private Instant requestedAt;
    private Instant startedAt;
    private Instant completedAt;

    @CreatedDate
    private Instant createdAt;

    @LastModifiedDate
    private Instant updatedAt;

    /** Currency of {@code baseFare}: the stored one, INR on a document written before currencies were recorded. */
    public String getBaseFareCurrency() {
        return AmountCurrency.stored(baseFareCurrency, baseFare);
    }

    /** Currency of {@code totalFare}: the stored one, INR on a document written before currencies were recorded. */
    public String getTotalFareCurrency() {
        return AmountCurrency.stored(totalFareCurrency, totalFare);
    }

    /** Currency of {@code tipAmount}: the stored one, INR on a document written before currencies were recorded. */
    public String getTipAmountCurrency() {
        return AmountCurrency.stored(tipAmountCurrency, tipAmount);
    }

    /** Currency of {@code overriddenFare}: the stored one, INR on a document written before currencies were recorded. */
    public String getOverriddenFareCurrency() {
        return AmountCurrency.stored(overriddenFareCurrency, overriddenFare);
    }

    @Override
    public void fillCurrencies(String currency) {
        baseFareCurrency = AmountCurrency.pick(baseFare, baseFareCurrency, currency);
        totalFareCurrency = AmountCurrency.pick(totalFare, totalFareCurrency, currency);
        tipAmountCurrency = AmountCurrency.pick(tipAmount, tipAmountCurrency, currency);
        overriddenFareCurrency = AmountCurrency.pick(overriddenFare, overriddenFareCurrency, currency);
    }
}
