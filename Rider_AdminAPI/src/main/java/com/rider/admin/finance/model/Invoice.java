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
import java.time.YearMonth;

@Data
@Document(collection = "invoices")
@DocumentTable("invoices")
public class Invoice implements CurrencyStamped, com.rider.admin.shared.persistence.TenantOwned {

    @Id
    private String id;

    /** Organization assigned by the verified caller; legacy null records belong to default. */
    @com.fasterxml.jackson.annotation.JsonProperty(access = com.fasterxml.jackson.annotation.JsonProperty.Access.READ_ONLY)
    private String tenantId;

    private String invoiceNumber;
    private String entityType; // DRIVER, VENDOR
    private String entityId;
    private String periodMonth; // yyyy-MM
    @Getter(AccessLevel.NONE)
    @Setter(AccessLevel.NONE)
    private BigDecimal subtotal;
    /** Currency (ISO 4217) of {@code subtotal}; absent on documents written before it existed (read as INR). */
    @JsonIgnore
    private String subtotalCurrency;
    @Getter(AccessLevel.NONE)
    @Setter(AccessLevel.NONE)
    private BigDecimal gstAmount;
    /** Currency (ISO 4217) of {@code gstAmount}; absent on documents written before it existed (read as INR). */
    @JsonIgnore
    private String gstAmountCurrency;
    @Getter(AccessLevel.NONE)
    @Setter(AccessLevel.NONE)
    private BigDecimal totalAmount;
    /** Currency (ISO 4217) of {@code totalAmount}; absent on documents written before it existed (read as INR). */
    @JsonIgnore
    private String totalAmountCurrency;

    private String s3Key;
    private String downloadUrl;
    private String status; // GENERATED, SENT, PAID

    @CreatedDate
    private Instant createdAt;

    /** Currency of {@code subtotal}: the stored one, INR on a document written before currencies were recorded. */
    public String getSubtotalCurrency() {
        return AmountCurrency.stored(subtotalCurrency, subtotal);
    }

    /** Currency of {@code gstAmount}: the stored one, INR on a document written before currencies were recorded. */
    public String getGstAmountCurrency() {
        return AmountCurrency.stored(gstAmountCurrency, gstAmount);
    }

    /** Currency of {@code totalAmount}: the stored one, INR on a document written before currencies were recorded. */
    public String getTotalAmountCurrency() {
        return AmountCurrency.stored(totalAmountCurrency, totalAmount);
    }

    /** {@code subtotal} with its currency, as the API shows it ({code, value}); null when not set. */
    public Money getSubtotal() {
        return Money.ofNullable(subtotal, getSubtotalCurrency());
    }

    /** Sets {@code subtotal} and its currency from the API shape (a legacy bare number is read in the deployment currency). */
    public void setSubtotal(Money money) {
        subtotal = Money.valueOf(money);
        subtotalCurrency = Money.codeOf(money);
    }

    /** {@code subtotal} as stored: a decimal without its currency. */
    public BigDecimal subtotalValue() {
        return subtotal;
    }

    /** Sets the stored {@code subtotal}; a missing currency is filled when the document is saved. */
    @JsonIgnore
    public void setSubtotalValue(BigDecimal value) {
        subtotal = value;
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
        subtotalCurrency = AmountCurrency.pick(subtotal, subtotalCurrency, currency);
        gstAmountCurrency = AmountCurrency.pick(gstAmount, gstAmountCurrency, currency);
        totalAmountCurrency = AmountCurrency.pick(totalAmount, totalAmountCurrency, currency);
    }
}
