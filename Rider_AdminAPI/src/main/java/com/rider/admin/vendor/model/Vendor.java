package com.rider.admin.vendor.model;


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
import com.rider.admin.shared.enums.VendorStatus;
import lombok.Data;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.mongodb.core.index.Indexed;
import com.rider.admin.shared.persistence.DocumentTable;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;
import java.util.List;

@Data
@Document(collection = "vendors")
@DocumentTable("vendors")
public class Vendor implements CurrencyStamped, com.rider.admin.shared.persistence.TenantOwned {

    @Id
    private String id;

    /** Organization assigned by the verified caller; legacy null records belong to default. */
    @com.fasterxml.jackson.annotation.JsonProperty(access = com.fasterxml.jackson.annotation.JsonProperty.Access.READ_ONLY)
    private String tenantId;

    private String businessName;
    private String ownerName;

    @Indexed(unique = true)
    private String email;

    private String phoneNumber;
    private String city;
    private VendorStatus status = VendorStatus.PENDING_REVIEW;

    // Encrypted PII fields
    private String gstNumberEncrypted;
    private String panEncrypted;
    private String bankAccountEncrypted;
    private String bankAccountName;
    private String ifscCode;
    private int expectedFleetSize;
    private List<String> vehicleTypes;

    // FCM device tokens for push notifications

    private double commissionPct = 0.0;
    private int totalVehicles = 0;
    private int totalDrivers = 0;
    @Field(targetType = FieldType.DECIMAL128)
    @Getter(AccessLevel.NONE)
    @Setter(AccessLevel.NONE)
    private BigDecimal totalEarnings = BigDecimal.ZERO;
    /** Currency (ISO 4217) of {@code totalEarnings}; absent on documents written before it existed (read as INR). */
    @JsonIgnore
    private String totalEarningsCurrency;

    private String rejectionReason;
    private String approvedBy;
    private Instant approvedAt;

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
