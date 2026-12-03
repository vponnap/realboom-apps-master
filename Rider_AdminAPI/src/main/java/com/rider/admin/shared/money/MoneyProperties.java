package com.rider.admin.shared.money;

import jakarta.validation.constraints.Pattern;
import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * The currency this deployment records an amount in when nothing else names one ({@code rider.admin.currency}, an ISO 4217
 * code). Every stored amount carries a currency next to it ({@code <field>Currency} in the Mongo document and in the
 * Postgres jsonb document); the document stores fill it from this value when the amount has none yet.
 */
@Getter
@Setter
@Validated
@ConfigurationProperties(prefix = MoneyConstants.PROPERTY_PREFIX)
public class MoneyProperties {

    @Pattern(regexp = MoneyConstants.CURRENCY_CODE_PATTERN)
    private String currency = MoneyConstants.DEFAULT_CURRENCY;
}
