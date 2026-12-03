package com.rider.pricingservice.domain;

import java.math.BigDecimal;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EntityListeners;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/** Ported from the monolith's booking.persistence.jpa.PromoCodeUsageEntity. */
@Entity
@EntityListeners(AmountCurrencyEntityListener.class)
@Table(name = "promo_code_usages")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PromoCodeUsageEntity {
    @Id
    private String id;
    private String userId;
    private String promoCode;
    private String rideId;
    @Column(name = "discount_amount", precision = 14, scale = 2)
    private BigDecimal discountAmount;
    /** Currency of {@code discountAmount}: the promo's currency (V8). */
    @Column(name = "discount_amount_currency", length = PricingConstants.CURRENCY_CODE_LENGTH)
    private String discountAmountCurrency;
    private LocalDateTime usedAt;

    /** Organization the redemption happened in; null for legacy rows and callers without one (V5 migration). */
    @Column(name = "tenant_id")
    private String tenantId;

    /** Records the discount in its currency when it has one, else in {@code defaultCurrency}; none without a discount. */
    public void recordAmountsIn(String defaultCurrency) {
        discountAmountCurrency = AmountCurrency.of(discountAmount, AmountCurrency.firstSet(discountAmountCurrency, defaultCurrency));
    }
}
