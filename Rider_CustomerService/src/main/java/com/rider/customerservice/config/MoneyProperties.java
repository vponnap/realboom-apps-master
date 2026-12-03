package com.rider.customerservice.config;

import com.rider.customerservice.shared.constants.MoneyConstants;
import com.rider.customerservice.shared.money.MoneyDefaults;
import jakarta.annotation.PostConstruct;
import jakarta.validation.constraints.Pattern;
import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;
import org.springframework.validation.annotation.Validated;

/**
 * The currency this deployment records an amount in when the request names none ({@code rider.currency}, an ISO 4217 code).
 * Every stored amount carries its own currency column (V9); this is the value written there for new amounts.
 */
@Data
@Component
@Validated
@ConfigurationProperties(prefix = "rider")
public class MoneyProperties {

    @Pattern(regexp = "[A-Z]{3}")
    private String currency = MoneyConstants.DEFAULT_CURRENCY;

    /**
     * Publishes {@link #currency} as the currency a legacy bare amount (a number without a currency) is read in, and the
     * currency of amounts this service sends without a stored one (welcome credits).
     *
     * @throws IllegalArgumentException at start-up when it is not an ISO 4217 code
     */
    @PostConstruct
    void publishCurrency() {
        MoneyDefaults.useCurrency(currency);
    }
}
