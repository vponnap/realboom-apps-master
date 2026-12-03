package com.rider.admin.finance.model;


import com.rider.admin.shared.money.Money;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.Setter;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.rider.admin.shared.money.AmountCurrency;
import com.rider.admin.shared.money.CurrencyStamped;
import com.rider.admin.shared.enums.PayoutStatus;
import lombok.Data;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.Id;
import com.rider.admin.shared.persistence.DocumentTable;
import org.springframework.data.mongodb.core.mapping.Document;

import java.math.BigDecimal;
import java.time.Instant;

@Data
@Document(collection = "payout_items")
@DocumentTable("payout_items")
public class PayoutItem implements CurrencyStamped, com.rider.admin.shared.persistence.TenantOwned {

    @Id
    private String id;

    /** Organization assigned by the verified caller; legacy null records belong to default. */
    @com.fasterxml.jackson.annotation.JsonProperty(access = com.fasterxml.jackson.annotation.JsonProperty.Access.READ_ONLY)
    private String tenantId;

    private String batchId;
    private String beneficiaryId;
    private String beneficiaryType; // DRIVER, VENDOR
    @Getter(AccessLevel.NONE)
    @Setter(AccessLevel.NONE)
    private BigDecimal amount;
    /** Currency (ISO 4217) of {@code amount}; absent on documents written before it existed (read as INR). */
    @JsonIgnore
    private String amountCurrency;
    private PayoutStatus status = PayoutStatus.PENDING;

    private String razorpayPayoutId;
    private String failureReason;

    @CreatedDate
    private Instant createdAt;

    /** Currency of {@code amount}: the stored one, INR on a document written before currencies were recorded. */
    public String getAmountCurrency() {
        return AmountCurrency.stored(amountCurrency, amount);
    }

    /** {@code amount} with its currency, as the API shows it ({code, value}); null when not set. */
    public Money getAmount() {
        return Money.ofNullable(amount, getAmountCurrency());
    }

    /** Sets {@code amount} and its currency from the API shape (a legacy bare number is read in the deployment currency). */
    public void setAmount(Money money) {
        amount = Money.valueOf(money);
        amountCurrency = Money.codeOf(money);
    }

    /** {@code amount} as stored: a decimal without its currency. */
    public BigDecimal amountValue() {
        return amount;
    }

    /** Sets the stored {@code amount}; a missing currency is filled when the document is saved. */
    @JsonIgnore
    public void setAmountValue(BigDecimal value) {
        amount = value;
    }

    @Override
    public void fillCurrencies(String currency) {
        amountCurrency = AmountCurrency.pick(amount, amountCurrency, currency);
    }
}
