package com.rider.pricingservice.discount;

import com.rider.pricingservice.domain.DiscountType;
import com.rider.pricingservice.domain.PricingConstants;
import com.rider.pricingservice.domain.PromoCodeEntity;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;

@Component
public class PercentageDiscountStrategy implements DiscountStrategy {

    @Override
    public boolean supports(String discountType) {
        return DiscountType.PERCENTAGE.name().equals(discountType);
    }

    @Override
    public BigDecimal calculate(PromoCodeEntity promo, BigDecimal fareAmount) {
        BigDecimal pct = promo.getDiscountValue() != null ? promo.getDiscountValue() : BigDecimal.ZERO;
        BigDecimal raw = fareAmount.multiply(pct).divide(PricingConstants.HUNDRED, 6, RoundingMode.HALF_UP);
        if (promo.getMaxDiscountAmount() != null) {
            raw = raw.min(promo.getMaxDiscountAmount());
        }
        return raw.setScale(2, RoundingMode.HALF_UP);
    }
}
