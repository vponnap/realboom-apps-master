package com.rider.admin.finance.model;


import com.rider.admin.shared.money.Money;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.Setter;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.rider.admin.shared.money.AmountCurrency;
import com.rider.admin.shared.money.CurrencyStamped;
import lombok.Data;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.Id;
import com.rider.admin.shared.persistence.DocumentTable;
import org.springframework.data.mongodb.core.mapping.Document;

import java.math.BigDecimal;
import java.time.Instant;

@Data
@Document(collection = "driver_earnings")
@DocumentTable("driver_earnings")
public class DriverEarnings implements CurrencyStamped, com.rider.admin.shared.persistence.TenantOwned {

    @Id
    private String id;

    /** Organization assigned by the verified caller; legacy null records belong to default. */
    @com.fasterxml.jackson.annotation.JsonProperty(access = com.fasterxml.jackson.annotation.JsonProperty.Access.READ_ONLY)
    private String tenantId;

    private String rideId;
    private String driverId;

    @Getter(AccessLevel.NONE)
    @Setter(AccessLevel.NONE)
    private BigDecimal grossAmount;

    /** Currency (ISO 4217) of {@code grossAmount}; absent on documents written before it existed (read as INR). */

    @JsonIgnore

    private String grossAmountCurrency;
    @Getter(AccessLevel.NONE)
    @Setter(AccessLevel.NONE)
    private BigDecimal platformCommission;
    /** Currency (ISO 4217) of {@code platformCommission}; absent on documents written before it existed (read as INR). */
    @JsonIgnore
    private String platformCommissionCurrency;
    @Getter(AccessLevel.NONE)
    @Setter(AccessLevel.NONE)
    private BigDecimal gstAmount;
    /** Currency (ISO 4217) of {@code gstAmount}; absent on documents written before it existed (read as INR). */
    @JsonIgnore
    private String gstAmountCurrency;
    @Getter(AccessLevel.NONE)
    @Setter(AccessLevel.NONE)
    private BigDecimal netPayable;
    /** Currency (ISO 4217) of {@code netPayable}; absent on documents written before it existed (read as INR). */
    @JsonIgnore
    private String netPayableCurrency;

    private String status; // PENDING, PAID, DISPUTED
    private String payoutBatchId;

    @CreatedDate
    private Instant createdAt;

    /** Currency of {@code grossAmount}: the stored one, INR on a document written before currencies were recorded. */
    public String getGrossAmountCurrency() {
        return AmountCurrency.stored(grossAmountCurrency, grossAmount);
    }

    /** Currency of {@code platformCommission}: the stored one, INR on a document written before currencies were recorded. */
    public String getPlatformCommissionCurrency() {
        return AmountCurrency.stored(platformCommissionCurrency, platformCommission);
    }

    /** Currency of {@code gstAmount}: the stored one, INR on a document written before currencies were recorded. */
    public String getGstAmountCurrency() {
        return AmountCurrency.stored(gstAmountCurrency, gstAmount);
    }

    /** Currency of {@code netPayable}: the stored one, INR on a document written before currencies were recorded. */
    public String getNetPayableCurrency() {
        return AmountCurrency.stored(netPayableCurrency, netPayable);
    }

    /** {@code grossAmount} with its currency, as the API shows it ({code, value}); null when not set. */
    public Money getGrossAmount() {
        return Money.ofNullable(grossAmount, getGrossAmountCurrency());
    }

    /** Sets {@code grossAmount} and its currency from the API shape (a legacy bare number is read in the deployment currency). */
    public void setGrossAmount(Money money) {
        grossAmount = Money.valueOf(money);
        grossAmountCurrency = Money.codeOf(money);
    }

    /** {@code grossAmount} as stored: a decimal without its currency. */
    public BigDecimal grossAmountValue() {
        return grossAmount;
    }

    /** Sets the stored {@code grossAmount}; a missing currency is filled when the document is saved. */
    @JsonIgnore
    public void setGrossAmountValue(BigDecimal value) {
        grossAmount = value;
    }

    /** {@code platformCommission} with its currency, as the API shows it ({code, value}); null when not set. */
    public Money getPlatformCommission() {
        return Money.ofNullable(platformCommission, getPlatformCommissionCurrency());
    }

    /** Sets {@code platformCommission} and its currency from the API shape (a legacy bare number is read in the deployment currency). */
    public void setPlatformCommission(Money money) {
        platformCommission = Money.valueOf(money);
        platformCommissionCurrency = Money.codeOf(money);
    }

    /** {@code platformCommission} as stored: a decimal without its currency. */
    public BigDecimal platformCommissionValue() {
        return platformCommission;
    }

    /** Sets the stored {@code platformCommission}; a missing currency is filled when the document is saved. */
    @JsonIgnore
    public void setPlatformCommissionValue(BigDecimal value) {
        platformCommission = value;
    }

    /** {@code gstAmount} with its currency, as the API shows it ({code, value}); null when not set. */
    public Money getGstAmount() {
        return Money.ofNullable(gstAmount, getGstAmountCurrency());
    }

    /** Sets {@code gstAmount} and its currency from the API shape (a legacy bare number is read in the deployment currency). */
    public void setGstAmount(Money money) {
        gstAmount = Money.valueOf(money);
        gstAmountCurrency = Money.codeOf(money);
    }

    /** {@code gstAmount} as stored: a decimal without its currency. */
    public BigDecimal gstAmountValue() {
        return gstAmount;
    }

    /** Sets the stored {@code gstAmount}; a missing currency is filled when the document is saved. */
    @JsonIgnore
    public void setGstAmountValue(BigDecimal value) {
        gstAmount = value;
    }

    /** {@code netPayable} with its currency, as the API shows it ({code, value}); null when not set. */
    public Money getNetPayable() {
        return Money.ofNullable(netPayable, getNetPayableCurrency());
    }

    /** Sets {@code netPayable} and its currency from the API shape (a legacy bare number is read in the deployment currency). */
    public void setNetPayable(Money money) {
        netPayable = Money.valueOf(money);
        netPayableCurrency = Money.codeOf(money);
    }

    /** {@code netPayable} as stored: a decimal without its currency. */
    public BigDecimal netPayableValue() {
        return netPayable;
    }

    /** Sets the stored {@code netPayable}; a missing currency is filled when the document is saved. */
    @JsonIgnore
    public void setNetPayableValue(BigDecimal value) {
        netPayable = value;
    }

    @Override
    public void fillCurrencies(String currency) {
        grossAmountCurrency = AmountCurrency.pick(grossAmount, grossAmountCurrency, currency);
        platformCommissionCurrency = AmountCurrency.pick(platformCommission, platformCommissionCurrency, currency);
        gstAmountCurrency = AmountCurrency.pick(gstAmount, gstAmountCurrency, currency);
        netPayableCurrency = AmountCurrency.pick(netPayable, netPayableCurrency, currency);
    }
}
