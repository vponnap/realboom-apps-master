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
@Document(collection = "payout_batches")
@DocumentTable("payout_batches")
public class PayoutBatch implements CurrencyStamped, com.rider.admin.shared.persistence.TenantOwned {

    @Id
    private String id;

    /** Organization assigned by the verified caller; legacy null records belong to default. */
    @com.fasterxml.jackson.annotation.JsonProperty(access = com.fasterxml.jackson.annotation.JsonProperty.Access.READ_ONLY)
    private String tenantId;

    private String batchReference;
    private String payoutType; // DRIVER, VENDOR
    @Getter(AccessLevel.NONE)
    @Setter(AccessLevel.NONE)
    private BigDecimal totalAmount;
    /** Currency (ISO 4217) of {@code totalAmount}; absent on documents written before it existed (read as INR). */
    @JsonIgnore
    private String totalAmountCurrency;
    private int itemCount;
    private PayoutStatus status = PayoutStatus.PENDING;
    private String mode; // RAZORPAY, BANK_TRANSFER

    private String initiatedBy;
    private Instant initiatedAt;
    private Instant processedAt;

    private String notes;
    private String failureReason;

    @CreatedDate
    private Instant createdAt;

    /** Currency of {@code totalAmount}: the stored one, INR on a document written before currencies were recorded. */
    public String getTotalAmountCurrency() {
        return AmountCurrency.stored(totalAmountCurrency, totalAmount);
    }

    /** {@code totalAmount} with its currency, as the API shows it ({code, value}); null when not set. */
    public Money getTotalAmount() {
        return Money.ofNullable(totalAmount, getTotalAmountCurrency());
    }

    /** Sets {@code totalAmount} and its currency from the API shape (a legacy bare number is read in the deployment currency). */
    public void setTotalAmount(Money money) {
        totalAmount = Money.valueOf(money);
        totalAmountCurrency = Money.codeOf(money);
    }

    /** {@code totalAmount} as stored: a decimal without its currency. */
    public BigDecimal totalAmountValue() {
        return totalAmount;
    }

    /** Sets the stored {@code totalAmount}; a missing currency is filled when the document is saved. */
    @JsonIgnore
    public void setTotalAmountValue(BigDecimal value) {
        totalAmount = value;
    }

    @Override
    public void fillCurrencies(String currency) {
        totalAmountCurrency = AmountCurrency.pick(totalAmount, totalAmountCurrency, currency);
    }
}
