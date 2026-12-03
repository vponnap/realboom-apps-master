package com.rider.pricingservice.dto;

import java.math.BigDecimal;

/**
 * Waiting charge rate of one city and vehicle type, read by Rider_RideService when the driver arrives at pickup.
 *
 * @param waitingChargePerMin money charged per started minute of waiting after the free minutes (scale 4, never null;
 *                            0 when the rate card charges no waiting)
 * @param cityCode            the city whose rate card answered (null when the default card or the built-in rates did)
 * @param vehicleType         the normalized vehicle type code
 */
public record WaitingRateResponse(BigDecimal waitingChargePerMin, String cityCode, String vehicleType) {
}
