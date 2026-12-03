package com.rider.pricingservice.service;



import com.rider.pricingservice.config.MoneyProperties;
import com.rider.pricingservice.shared.money.Money;
import com.rider.pricingservice.config.PricingSettings;
import com.rider.pricingservice.domain.PricingConstants;
import com.rider.pricingservice.dto.LongPickupFeeRequest;
import com.rider.pricingservice.dto.LongPickupFeeResponse;
import com.rider.pricingservice.security.TenantAccess;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * The optional per-city long-pickup fee (design 7.6): charged when the accepted driver is farther from the pickup than
 * {@code pricing.longPickup.freeKm}. Off by default ({@code freeKm = 0}). The estimate cannot know the driver, so it
 * only shows the cap ({@link #maxFeeShown}); the exact fee is fixed by Rider_RideService when a driver accepts.
 */
@Service
@RequiredArgsConstructor
public class LongPickupFeeService {

    private final PricingSettings settings;
    /** Currency of the fee: the settings are amounts in the deployment's currency. */
    private final MoneyProperties moneyProperties;

    /** The fee for the request's city and distance, for the caller's organization. */
    public LongPickupFeeResponse compute(LongPickupFeeRequest request) {
        String city = CityResolver.normalize(request.cityCode());
        String tenantId = TenantAccess.stamp();
        BigDecimal freeKm = settings.longPickupFreeKm(city, tenantId);
        BigDecimal perKmFee = settings.longPickupPerKmFee(city, tenantId);
        BigDecimal maxFee = settings.longPickupMaxFee(city, tenantId);
        BigDecimal fee = fee(BigDecimal.valueOf(request.pickupDistanceKm()), freeKm, perKmFee, maxFee);
        String currency = moneyProperties.getCurrency();
        return new LongPickupFeeResponse(Money.of(fee, currency), freeKm, perKmFee, Money.ofNullable(maxFee, currency));
    }

    /**
     * {@code min(max(0, distanceKm - freeKm) x perKmFee, maxFee when > 0)}, rounded to 2 decimals; 0 when
     * {@code freeKm} is 0 or less (fee off).
     */
    public static BigDecimal fee(BigDecimal distanceKm, BigDecimal freeKm, BigDecimal perKmFee, BigDecimal maxFee) {
        if (freeKm == null || freeKm.signum() <= 0 || distanceKm == null || perKmFee == null) {
            return zero();
        }
        BigDecimal extraKm = distanceKm.subtract(freeKm).max(BigDecimal.ZERO);
        BigDecimal fee = extraKm.multiply(perKmFee);
        if (maxFee != null && maxFee.signum() > 0) {
            fee = fee.min(maxFee);
        }
        return fee.setScale(PricingConstants.MONEY_SCALE, RoundingMode.HALF_UP);
    }

    /**
     * The "may include a pickup fee of up to X" amount for an estimate: the cap when the fee is on and capped, null when
     * the fee is off (freeKm 0 or perKmFee 0) or has no cap (the amount cannot be bounded before a driver accepts).
     */
    public BigDecimal maxFeeShown(String cityCode, String tenantId) {
        BigDecimal freeKm = settings.longPickupFreeKm(cityCode, tenantId);
        BigDecimal perKmFee = settings.longPickupPerKmFee(cityCode, tenantId);
        BigDecimal maxFee = settings.longPickupMaxFee(cityCode, tenantId);
        if (freeKm.signum() <= 0 || perKmFee.signum() <= 0 || maxFee.signum() <= 0) {
            return null;
        }
        return maxFee.setScale(PricingConstants.MONEY_SCALE, RoundingMode.HALF_UP);
    }

    private static BigDecimal zero() {
        return BigDecimal.ZERO.setScale(PricingConstants.MONEY_SCALE);
    }
}
