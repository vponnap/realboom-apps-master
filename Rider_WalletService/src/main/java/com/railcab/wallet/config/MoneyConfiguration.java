package com.railcab.wallet.config;

import com.railcab.wallet.common.money.LedgerCurrency;
import org.springframework.context.annotation.Configuration;

/** Hands the configured ledger currency ({@code railcab.wallet.currency}) to the wire money helpers at startup. */
@Configuration
public class MoneyConfiguration {

    public MoneyConfiguration(WalletMoneyProperties money) {
        LedgerCurrency.configure(money.currency());
    }
}
