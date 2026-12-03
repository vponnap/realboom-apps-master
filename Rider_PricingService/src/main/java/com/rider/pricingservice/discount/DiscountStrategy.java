package com.rider.pricingservice.discount;

import java.math.BigDecimal;

import com.rider.pricingservice.domain.PromoCodeEntity;

public interface DiscountStrategy {
    boolean supports(String discountType);
    BigDecimal calculate(PromoCodeEntity promo, BigDecimal fareAmount);
}
