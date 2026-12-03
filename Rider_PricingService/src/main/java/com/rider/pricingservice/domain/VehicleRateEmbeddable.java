package com.rider.pricingservice.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import lombok.Data;

import java.math.BigDecimal;

/**
 * Per-vehicle-type rate card, embedded as a row per (fare_config_id, vehicle_type).
 * Money values are exact decimals, each with its own currency (V8); {@code nightChargePct} is a percentage, not money.
 */
@Embeddable
@Data
public class VehicleRateEmbeddable {
    @Column(precision = 14, scale = 2)
    private BigDecimal baseFare = BigDecimal.ZERO;
    @Column(precision = 14, scale = 4)
    private BigDecimal perKmRate = BigDecimal.ZERO;
    @Column(precision = 14, scale = 4)
    private BigDecimal perMinuteRate = BigDecimal.ZERO;
    @Column(precision = 14, scale = 2)
    private BigDecimal minimumFare = BigDecimal.ZERO;
    private double nightChargePct;
    @Column(precision = 14, scale = 4)
    private BigDecimal waitingChargePerMin = BigDecimal.ZERO;

    @Column(length = PricingConstants.CURRENCY_CODE_LENGTH)
    private String baseFareCurrency;
    @Column(length = PricingConstants.CURRENCY_CODE_LENGTH)
    private String perKmRateCurrency;
    @Column(length = PricingConstants.CURRENCY_CODE_LENGTH)
    private String perMinuteRateCurrency;
    @Column(length = PricingConstants.CURRENCY_CODE_LENGTH)
    private String minimumFareCurrency;
    @Column(length = PricingConstants.CURRENCY_CODE_LENGTH)
    private String waitingChargePerMinCurrency;

    /** Records every amount of this rate in {@code currency} (an amount that is not set gets none). */
    public void recordAmountsIn(String currency) {
        baseFareCurrency = AmountCurrency.of(baseFare, currency);
        perKmRateCurrency = AmountCurrency.of(perKmRate, currency);
        perMinuteRateCurrency = AmountCurrency.of(perMinuteRate, currency);
        minimumFareCurrency = AmountCurrency.of(minimumFare, currency);
        waitingChargePerMinCurrency = AmountCurrency.of(waitingChargePerMin, currency);
    }
}
