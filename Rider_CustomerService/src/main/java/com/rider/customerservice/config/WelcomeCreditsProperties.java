package com.rider.customerservice.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;

/** The credits every new customer receives ({@code rider.welcome-credits.*}). */
@Data
@Component
@ConfigurationProperties(prefix = "rider.welcome-credits")
public class WelcomeCreditsProperties {

    private BigDecimal amount = new BigDecimal("1000");

    /** The ride app's code in the wallet; it must exist there (Wallet administration, Apps) and may issue credits. */
    private String appCode = "BESTRIDE_RIDER_APP";

    /** How many customers one run picks up. */
    private int batchSize = 50;
}
