package com.rider.pricingservice.dto;

import com.rider.pricingservice.shared.money.Money;
import lombok.Builder;
import lombok.Data;

/**
 * Itemized fare breakdown for one vehicle type. total = max(subtotal x surge + zonePickupFee + zoneDropFee +
 * outsideAreaFee, minimumFare) - discountAmount. quoteToken (see FareQuoteService) locks
 * this exact fare for a short window so a future Ride service can verify the quoted price
 * wasn't tampered with before creating a ride. Every amount is {code, value} in the rate card's currency (money stage 3).
 */
@Data
@Builder
public class FareEstimateResponse {
    private String vehicleType;
    private double distanceKm;
    private double durationMinutes;

    private Money baseFare;
    private Money distanceCharge;
    private Money timeCharge;
    private Money nightChargeAmount;
    private Money waitingChargeAmount;
    /** baseFare + distanceCharge + timeCharge + nightChargeAmount + waitingChargeAmount */
    private Money subtotal;

    private double surgeMultiplier;
    private Money surgeAmount;

    private String promoCode;
    private Money discountAmount;

    private Money minimumFare;
    /** Final payable amount after surge, minimum-fare floor, and promo discount. */
    private Money total;

    private String quoteToken;
    private Long quoteExpiresAtEpochMillis;

    /* City and area fields (design CITY_SERVICE_AREA_RADIUS_AND_FARES.md 7.6). All additive: older callers ignore them. */

    /** City the fare was priced for; null when no city is known. */
    private String cityCode;
    /** TRUE pickup inside a LIVE city, FALSE outside every city or city not LIVE, null when it cannot be told. */
    private Boolean serviceable;
    /** False when the pickup is inside a RESTRICTED zone or a zone with pickups off (zones on only). */
    @Builder.Default
    private boolean pickupAllowed = true;
    /** Whether the drop lies inside the pickup city's area; null when unknown. */
    private Boolean dropInsideArea;
    private String pickupZoneId;
    private String pickupZoneName;
    private String pickupZoneType;
    private String dropZoneId;
    private String dropZoneName;
    private String dropZoneType;
    /** Fixed fee of the pickup zone (not surged). */
    private Money zonePickupFee;
    /** Fixed fee of the drop zone (not surged). */
    private Money zoneDropFee;
    /** Drop's distance outside the pickup city (km); null when unknown. */
    private Double outsideAreaKm;
    /** {@code pricing.outsideArea.perKmFee x outsideAreaKm} when {@code ride.dropOutsideArea=ALLOW_WITH_FEE}, else 0. */
    private Money outsideAreaFee;
    /** Largest long-pickup fee a driver's acceptance may add; null when that fee is off or uncapped. */
    private Money longPickupFeeMax;
    /** City of the rate card used; null = the organization's default card (or the built-in fallback rates). */
    private String fareConfigCityCode;
}
