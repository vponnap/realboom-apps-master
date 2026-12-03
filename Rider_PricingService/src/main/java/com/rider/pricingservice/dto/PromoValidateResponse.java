package com.rider.pricingservice.dto;


import com.rider.pricingservice.shared.money.Money;
import java.math.BigDecimal;

public record PromoValidateResponse(
        boolean valid,
        Money discountAmount,
        Money finalAmount,
        String message,
        String promoCode,
        String discountType,
        /** Percent for PERCENTAGE, an amount for FLAT: the promo's own setting, kept a plain number. */
        BigDecimal discountValue
) {}
