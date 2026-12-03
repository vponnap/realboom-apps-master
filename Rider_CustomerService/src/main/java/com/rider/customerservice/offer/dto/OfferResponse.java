package com.rider.customerservice.offer.dto;

import com.rider.customerservice.shared.money.Money;
import java.math.BigDecimal;
import java.util.List;

/**
 * Ported field-for-field from Rider_BookingsAPI's OfferController#toOffer's Map shape. {@code maxDiscountAmount} and
 * {@code minOrderAmount} are {@code {code, value}}. {@code discountValue} stays a plain number: it is a percentage for a
 * PERCENTAGE promo and the flat amount only for a FLAT one, so its meaning is given by {@code discountType}.
 */
public record OfferResponse(
        String code,
        String description,
        String discountType,
        BigDecimal discountValue,
        Money maxDiscountAmount,
        Money minOrderAmount,
        String validUntil,
        List<String> applicableVehicleTypes
) {
}
