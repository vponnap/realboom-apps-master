package com.rider.rideservice.client.dto;

import java.math.BigDecimal;

/**
 * Pricing's answer to {@code GET /internal/pricing/waiting-rate} (inside the {@code ResponseEnvelope}).
 *
 * @param waitingChargePerMin charge per started waiting minute after the free minutes (0 = no waiting charge)
 * @param cityCode            the city whose rate card answered, null for the default card or built-in rates
 * @param vehicleType         the normalized vehicle type
 */
public record WaitingRateResponse(BigDecimal waitingChargePerMin, String cityCode, String vehicleType) {}
