package com.railcab.wallet;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Entry point of the RealBoom wallet and double-entry ledger service: one credit wallet per UAM identity, usable in
 * every app, with agent loads, holds, refunds, commission and system-level reports. See {@code README.md} and
 * {@code docs/WALLET_LEDGER_SERVICE_DESIGN.md}.
 */
@SpringBootApplication
@ConfigurationPropertiesScan
@EnableScheduling
public class WalletServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(WalletServiceApplication.class, args);
    }
}
