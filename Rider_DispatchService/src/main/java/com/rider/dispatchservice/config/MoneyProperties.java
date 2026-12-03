package com.rider.dispatchservice.config;

import com.rider.dispatchservice.shared.constants.MoneyConstants;
import com.rider.dispatchservice.shared.money.DefaultCurrency;
import jakarta.validation.constraints.Pattern;
import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;
import org.springframework.validation.annotation.Validated;

/**
 * The currency this deployment reads an amount in when nothing names one ({@code rider.dispatch.currency}, an ISO 4217 code,
 * default INR): a legacy bare-number fare from the ride service during the money stage-3 rollout is read in it.
 */
@Getter
@Setter
@Component
@Validated
@ConfigurationProperties(prefix = "rider.dispatch")
public class MoneyProperties implements DefaultCurrency {

    @Pattern(regexp = MoneyConstants.CURRENCY_CODE_REGEX)
    private String currency = MoneyConstants.DEFAULT_CURRENCY;

    @Override
    public String currency() {
        return currency;
    }
}
