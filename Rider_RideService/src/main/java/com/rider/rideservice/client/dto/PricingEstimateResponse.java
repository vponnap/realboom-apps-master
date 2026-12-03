package com.rider.rideservice.client.dto;


import com.rider.rideservice.shared.Money;
import java.math.BigDecimal;

/**
 * Field names/types match Rider_PricingService's FareEstimateResponse exactly so Jackson
 * can deserialize it (after unwrapping ResponseEnvelope) — {@link #estimatedFare()} is a
 * derived convenience accessor for the existing call sites, not a JSON property.
 * <p>
 * The city and zone fields (from {@code cityCode} on) are all nullable: an older Pricing build does not send them,
 * and null means "not known", never "refused". Only {@code pickupAllowed == FALSE} is read as a refusal.
 */
public record PricingEstimateResponse(
        String vehicleType,
        Double distanceKm,
        Double durationMinutes,
        Money total,
        String promoCode,
        Money discountAmount,
        Double surgeMultiplier,
        String quoteToken,
        Long quoteExpiresAtEpochMillis,
        String cityCode,
        Boolean serviceable,
        Boolean pickupAllowed,
        Boolean dropInsideArea,
        String pickupZoneId,
        String pickupZoneName,
        String pickupZoneType,
        String dropZoneId,
        String dropZoneName,
        String dropZoneType,
        Money zonePickupFee,
        Money zoneDropFee,
        Double outsideAreaKm,
        Money outsideAreaFee,
        Money longPickupFeeMax,
        String fareConfigCityCode
) {
    /** The estimate with only the fare fields Pricing has always sent (every city and zone field null), amounts in the default currency. */
    public static PricingEstimateResponse ofFare(String vehicleType, Double distanceKm, Double durationMinutes,
                                                 BigDecimal total, String promoCode, BigDecimal discountAmount,
                                                 Double surgeMultiplier, String quoteToken,
                                                 Long quoteExpiresAtEpochMillis) {
        return new PricingEstimateResponse(vehicleType, distanceKm, durationMinutes,
                Money.ofNullable(total, Money.DEFAULT_CURRENCY), promoCode,
                Money.ofNullable(discountAmount, Money.DEFAULT_CURRENCY), surgeMultiplier, quoteToken, quoteExpiresAtEpochMillis, null, null, null, null, null, null, null, null, null, null, null, null,
                null, null, null, null);
    }

    /** The final payable amount — the value of {@link #total()}. */
    public BigDecimal estimatedFare() {
        return Money.valueOf(total);
    }

    public Long quoteExpiresAtEpochMs() {
        return quoteExpiresAtEpochMillis;
    }

    /** True only when Pricing explicitly says pickups are not allowed at this point (a restricted zone). */
    public boolean pickupRefused() {
        return Boolean.FALSE.equals(pickupAllowed);
    }
}
