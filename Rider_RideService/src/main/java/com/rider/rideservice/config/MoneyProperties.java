package com.rider.rideservice.config;

import com.rider.rideservice.shared.DefaultCurrency;
import com.rider.rideservice.shared.Money;
import jakarta.validation.constraints.Pattern;
import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;
import org.springframework.validation.annotation.Validated;

/**
 * The currency this deployment records an amount in when nothing else names one ({@code rider.ride.currency}, an ISO 4217
 * code, default INR). Every stored amount carries a currency (V20): a ride's amounts take the currency the ride is already
 * recorded in, and a new ride, its trip history row and the daily stats take this value.
 */
@Getter
@Setter
@Component
@Validated
@ConfigurationProperties(prefix = "rider.ride")
public class MoneyProperties implements DefaultCurrency {

    @Pattern(regexp = Money.CURRENCY_CODE_REGEX)
    private String currency = Money.DEFAULT_CURRENCY;

    @Override
    public String currency() {
        return currency;
    }
}
