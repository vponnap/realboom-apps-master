package com.rider.pricingservice.discount;

import com.rider.pricingservice.domain.DiscountType;
import com.rider.pricingservice.domain.PromoCodeEntity;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;

@Component
public class FlatDiscountStrategy implements DiscountStrategy {

    @Override
    public boolean supports(String discountType) {
        return discountType == null || discountType.isBlank() || DiscountType.FLAT.name().equals(discountType);
    }

    @Override
    public BigDecimal calculate(PromoCodeEntity promo, BigDecimal fareAmount) {
        BigDecimal flat = promo.getDiscountValue() != null ? promo.getDiscountValue() : BigDecimal.ZERO;
        return flat.min(fareAmount).setScale(2, RoundingMode.HALF_UP);
    }
}
