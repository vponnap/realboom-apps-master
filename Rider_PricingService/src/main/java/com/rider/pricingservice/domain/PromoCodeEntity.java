package com.rider.pricingservice.domain;

import java.math.BigDecimal;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EntityListeners;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Builder.Default;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.List;

/** Ported from the monolith's booking.persistence.jpa.PromoCodeEntity. */
@Entity
@EntityListeners(AmountCurrencyEntityListener.class)
@Table(name = "promo_codes")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PromoCodeEntity {
    @Id
    private String id;

    /** Unique per organization (shared rows have no organization): see the V5 migration. */
    private String code;

    /** Organization that owns this row; null = shared by every organization (V5 migration). */
    @Column(name = "tenant_id")
    private String tenantId;


    private String description;

    /** PERCENTAGE | FLAT */
    private String discountType;

    /** Percent (0-100) for PERCENTAGE; rupees for FLAT */
    @Column(name = "discount_value", precision = 14, scale = 4)
    private BigDecimal discountValue;

    /** Maximum discount cap in rupees — only for PERCENTAGE type */
    @Column(name = "max_discount_amount", precision = 14, scale = 2)
    private BigDecimal maxDiscountAmount;

    @Default
    @Column(name = "min_order_amount", precision = 14, scale = 2)
    private BigDecimal minOrderAmount = BigDecimal.ZERO;

    /** Currency of {@code discountValue}: set only for a flat (non-percentage) promo (V8). */
    @Column(name = "discount_value_currency", length = PricingConstants.CURRENCY_CODE_LENGTH)
    private String discountValueCurrency;

    /** Currency of {@code maxDiscountAmount} (V8). */
    @Column(name = "max_discount_amount_currency", length = PricingConstants.CURRENCY_CODE_LENGTH)
    private String maxDiscountAmountCurrency;

    /** Currency of {@code minOrderAmount} (V8). */
    @Column(name = "min_order_amount_currency", length = PricingConstants.CURRENCY_CODE_LENGTH)
    private String minOrderAmountCurrency;

    /** 0 = unlimited */
    @Default
    private Integer usageLimit = 0;

    @Default
    private Integer usedCount = 0;

    @Default
    private Integer perUserLimit = 1;

    private LocalDateTime validFrom;
    private LocalDateTime validUntil;

    @Default
    private Boolean isActive = true;

    /** null/empty = all vehicle types */
    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "promo_code_vehicle_types", joinColumns = @JoinColumn(name = "promo_code_id"))
    @Column(name = "vehicle_type")
    private List<String> applicableVehicleTypes;

    /**
     * The currency the promo's amounts are recorded in (its first stored amount currency), else {@code defaultCurrency}.
     * A redemption of the promo is recorded in this currency.
     */
    public String currencyOr(String defaultCurrency) {
        return currencyOf(defaultCurrency);
    }

    /**
     * Records the promo's amounts in its currency ({@link #currencyOr}); the discount value only when it is an amount, not
     * a percentage.
     */
    public void recordAmountsIn(String defaultCurrency) {
        String currency = currencyOf(defaultCurrency);
        discountValueCurrency = DiscountType.PERCENTAGE.name().equals(discountType) ? null
                : AmountCurrency.of(discountValue, currency);
        maxDiscountAmountCurrency = AmountCurrency.of(maxDiscountAmount, currency);
        minOrderAmountCurrency = AmountCurrency.of(minOrderAmount, currency);
    }

    private String currencyOf(String defaultCurrency) {
        return AmountCurrency.firstSet(minOrderAmountCurrency,
                AmountCurrency.firstSet(maxDiscountAmountCurrency,
                        AmountCurrency.firstSet(discountValueCurrency, defaultCurrency)));
    }
}
