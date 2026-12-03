package com.rider.admin.driver.model;


import com.rider.admin.shared.money.Money;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.Setter;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.rider.admin.shared.money.AmountCurrency;
import com.rider.admin.shared.money.CurrencyStamped;
import java.math.BigDecimal;
import org.springframework.data.mongodb.core.mapping.Field;
import org.springframework.data.mongodb.core.mapping.FieldType;
import com.rider.admin.shared.enums.DriverStatus;
import com.rider.admin.shared.enums.VehicleType;
import com.rider.admin.shared.persistence.DocumentTable;
import lombok.Data;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;

/**
 * AdminAPI's own record of a driver's onboarding/admin-lifecycle state (approve/reject/suspend/
 * bgv-clear) -- the operational record (online status, vehicle in use, ride-matching eligibility)
 * lives in Rider_DispatchService and is kept in sync via DispatchServiceClient on every lifecycle
 * transition here; KYC documents are read live from Rider_DMS (DmsClient), not stored locally.
 */
@Data
@Document(collection = "drivers")
@DocumentTable("drivers")
public class Driver implements CurrencyStamped, com.rider.admin.shared.persistence.TenantOwned {

    @Id
    private String id;

    /** Organization assigned by the verified caller; legacy null records belong to default. */
    @com.fasterxml.jackson.annotation.JsonProperty(access = com.fasterxml.jackson.annotation.JsonProperty.Access.READ_ONLY)
    private String tenantId;

    @Indexed(unique = true)
    private String phoneNumber;

    private String fullName;
    private String email;
    private DriverStatus status = DriverStatus.REGISTERED;

    private VehicleType preferredVehicleType;
    private String currentVehicleId;

    private boolean vendorDriver = false;
    private String vendorId;

    private String rejectionReason;
    private String suspensionReason;
    private String suspendedBy;
    private Instant suspendedAt;

    private boolean bgvCleared = false;
    private String bgvClearedBy;
    private Instant bgvClearedAt;

    private int totalRides = 0;
    @Field(targetType = FieldType.DECIMAL128)
    @Getter(AccessLevel.NONE)
    @Setter(AccessLevel.NONE)
    private BigDecimal totalEarnings = BigDecimal.ZERO;
    /** Currency (ISO 4217) of {@code totalEarnings}; absent on documents written before it existed (read as INR). */
    @JsonIgnore
    private String totalEarningsCurrency;
    private double rating = 0.0;

    @CreatedDate
    private Instant createdAt;

    @LastModifiedDate
    private Instant updatedAt;

    /** Currency of {@code totalEarnings}: the stored one, INR on a document written before currencies were recorded. */
    public String getTotalEarningsCurrency() {
        return AmountCurrency.stored(totalEarningsCurrency, totalEarnings);
    }

    /** {@code totalEarnings} with its currency, as the API shows it ({code, value}); null when not set. */
    public Money getTotalEarnings() {
        return Money.ofNullable(totalEarnings, getTotalEarningsCurrency());
    }

    /** Sets {@code totalEarnings} and its currency from the API shape (a legacy bare number is read in the deployment currency). */
    public void setTotalEarnings(Money money) {
        totalEarnings = Money.valueOf(money);
        totalEarningsCurrency = Money.codeOf(money);
    }

    /** {@code totalEarnings} as stored: a decimal without its currency. */
    public BigDecimal totalEarningsValue() {
        return totalEarnings;
    }

    /** Sets the stored {@code totalEarnings}; a missing currency is filled when the document is saved. */
    @JsonIgnore
    public void setTotalEarningsValue(BigDecimal value) {
        totalEarnings = value;
    }

    @Override
    public void fillCurrencies(String currency) {
        totalEarningsCurrency = AmountCurrency.pick(totalEarnings, totalEarningsCurrency, currency);
    }
}
