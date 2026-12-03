package com.railcab.wallet.config;

import jakarta.validation.constraints.Pattern;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * The currency of this deployment's ledger ({@code railcab.wallet.currency}, an ISO 4217 code, default INR). Every stored
 * amount carries a currency (V17); no wallet request names one yet, so the persistence adapters write this value next to every
 * amount they insert. The ledger never adds amounts of different currencies: one deployment keeps one currency.
 *
 * @param currency three-letter upper-case ISO 4217 code
 */
@Validated
@ConfigurationProperties(prefix = "railcab.wallet")
public record WalletMoneyProperties(@Pattern(regexp = WalletConfigConstants.CURRENCY_CODE_PATTERN) String currency) {

    /** Applies the default currency. */
    public WalletMoneyProperties {
        currency = currency == null || currency.isBlank() ? WalletConfigConstants.DEFAULT_CURRENCY : currency.trim();
    }
}
