package com.rider.admin.finance.model;


import com.rider.admin.shared.money.Money;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.Setter;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.rider.admin.shared.money.AmountCurrency;
import com.rider.admin.shared.money.CurrencyStamped;
import com.rider.admin.shared.enums.DisputeStatus;
import lombok.Data;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.Id;
import com.rider.admin.shared.persistence.DocumentTable;
import org.springframework.data.mongodb.core.mapping.Document;

import java.math.BigDecimal;
import java.time.Instant;

@Data
@Document(collection = "earnings_disputes")
@DocumentTable("earnings_disputes")
public class EarningsDispute implements CurrencyStamped, com.rider.admin.shared.persistence.TenantOwned {

    @Id
    private String id;

    /** Organization assigned by the verified caller; legacy null records belong to default. */
    @com.fasterxml.jackson.annotation.JsonProperty(access = com.fasterxml.jackson.annotation.JsonProperty.Access.READ_ONLY)
    private String tenantId;

    private String rideId;
    private String beneficiaryId;
    private String beneficiaryType; // DRIVER, VENDOR
    private String reason;
    @Getter(AccessLevel.NONE)
    @Setter(AccessLevel.NONE)
    private BigDecimal claimedAmount;
    /** Currency (ISO 4217) of {@code claimedAmount}; absent on documents written before it existed (read as INR). */
    @JsonIgnore
    private String claimedAmountCurrency;
    private DisputeStatus status = DisputeStatus.OPEN;

    private String resolvedBy;
    private String resolutionNotes;
    private Instant resolvedAt;

    @CreatedDate
    private Instant createdAt;

    /** Currency of {@code claimedAmount}: the stored one, INR on a document written before currencies were recorded. */
    public String getClaimedAmountCurrency() {
        return AmountCurrency.stored(claimedAmountCurrency, claimedAmount);
    }

    /** {@code claimedAmount} with its currency, as the API shows it ({code, value}); null when not set. */
    public Money getClaimedAmount() {
        return Money.ofNullable(claimedAmount, getClaimedAmountCurrency());
    }

    /** Sets {@code claimedAmount} and its currency from the API shape (a legacy bare number is read in the deployment currency). */
    public void setClaimedAmount(Money money) {
        claimedAmount = Money.valueOf(money);
        claimedAmountCurrency = Money.codeOf(money);
    }

    /** {@code claimedAmount} as stored: a decimal without its currency. */
    public BigDecimal claimedAmountValue() {
        return claimedAmount;
    }

    /** Sets the stored {@code claimedAmount}; a missing currency is filled when the document is saved. */
    @JsonIgnore
    public void setClaimedAmountValue(BigDecimal value) {
        claimedAmount = value;
    }

    @Override
    public void fillCurrencies(String currency) {
        claimedAmountCurrency = AmountCurrency.pick(claimedAmount, claimedAmountCurrency, currency);
    }
}
