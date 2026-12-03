package com.rider.pricingservice.config;

import com.rider.pricingservice.domain.DefaultCurrency;
import com.rider.pricingservice.domain.PricingConstants;
import jakarta.validation.constraints.Pattern;
import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;
import org.springframework.validation.annotation.Validated;

/**
 * The currency this deployment records an amount in when nothing else names one ({@code rider.pricing.currency}, an ISO 4217
 * code, default INR). Every stored amount carries a currency (V8): rate cards, geo zones and promo codes are written in this
 * currency (an existing zone keeps the currency it already has), and a promo redemption takes its promo's currency.
 */
@Getter
@Setter
@Component
@Validated
@ConfigurationProperties(prefix = "rider.pricing")
public class MoneyProperties implements DefaultCurrency {

    @Pattern(regexp = PricingConstants.CURRENCY_CODE_REGEX)
    private String currency = PricingConstants.DEFAULT_CURRENCY;

    @Override
    public String currency() {
        return currency;
    }
}
