package com.matrimonial.api.config;

import com.matrimonial.api.util.MoneyConstants;
import jakarta.validation.constraints.Pattern;
import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * The currency this deployment records an amount in when the request does not name one ({@code matrimonial.currency}, an ISO
 * 4217 code). Payments, refunds, plans, packs and the onboarding fee carry their own currency column; this value is used for
 * the amounts that had none: a profile's annual income and a partner preference's income range.
 */
@Data
@Validated
@ConfigurationProperties(prefix = MoneyConstants.PROPERTY_PREFIX)
public class MoneyProperties {

    @Pattern(regexp = MoneyConstants.CURRENCY_CODE_PATTERN)
    private String currency = MoneyConstants.DEFAULT_CURRENCY;
}
