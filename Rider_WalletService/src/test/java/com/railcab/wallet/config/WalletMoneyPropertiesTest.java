package com.railcab.wallet.config;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/** The ledger currency defaults to INR and keeps a configured code. */
class WalletMoneyPropertiesTest {

    @Test
    void defaultsToInr() {
        assertThat(new WalletMoneyProperties(null).currency()).isEqualTo("INR");
        assertThat(new WalletMoneyProperties("  ").currency()).isEqualTo("INR");
    }

    @Test
    void keepsAConfiguredCode() {
        assertThat(new WalletMoneyProperties(" AED ").currency()).isEqualTo("AED");
    }
}
