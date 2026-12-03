package com.rider.pricingservice.dto;


import com.rider.pricingservice.shared.money.Money;
import java.math.BigDecimal;

/**
 * Long-pickup fee for one accepted driver, with the settings it was computed from.
 *
 * @param fee      {@code min(max(0, distance - freeKm) x perKmFee, maxFee when > 0)}; 0 when {@code freeKm} is 0 (off)
 * @param freeKm   free pickup distance (0 = fee off)
 * @param perKmFee fee per km beyond the free distance (a per-km rate, a plain number)
 * @param maxFee   cap (0 = no cap)
 */
public record LongPickupFeeResponse(Money fee, BigDecimal freeKm, BigDecimal perKmFee, Money maxFee) {
}
