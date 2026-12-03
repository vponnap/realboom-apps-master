package com.rider.rideservice.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.time.Duration;

/** Settling wallet-paid rides on Rider_WalletService ({@code rider.wallet.*}). */
@Data
@Component
@ConfigurationProperties(prefix = "rider.wallet")
public class RideWalletProperties {

    /** The ride app's code in the wallet; it must exist there (Wallet administration, Apps) and may consume credits. */
    private String appCode = "BESTRIDE_RIDER_APP";

    /** How many rides one settlement run picks up. */
    private int batchSize = 50;

    /**
     * Only rides created within this window are settled, so rides that were left waiting for payment before wallet
     * settlement existed are never charged after the fact.
     */
    private Duration settlementWindow = Duration.ofHours(48);

    /** Wait before the first retry of a ride whose settlement failed; it doubles on every further failure. */
    private Duration settlementRetryBase = Duration.ofSeconds(30);

    /** Longest wait between settlement tries of one ride. */
    private Duration settlementRetryMax = Duration.ofMinutes(10);

    /**
     * No new ride is started once a run has taken this long, so a run (plus the one wallet call still in progress)
     * ends well inside the job's lock (lockAtMostFor 2 minutes) and never overlaps the next run.
     */
    private Duration settlementRunBudget = Duration.ofSeconds(90);
}
