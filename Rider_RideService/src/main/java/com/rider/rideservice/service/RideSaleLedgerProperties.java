package com.rider.rideservice.service;

import java.time.Duration;
import com.rider.rideservice.shared.Money;
import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/** Booking each finished ride's sale to the commission ledger in Rider_FranchiseService ({@code rider.sales-ledger.*}). */
@Data
@Component
@ConfigurationProperties(prefix = "rider.sales-ledger")
public class RideSaleLedgerProperties {

    /** Off by default: on once the organizations' ride commission plans exist (docs/OPERATING_MODEL_DESIGN.md, section 6). */
    private boolean enabled = false;

    /** How many rides one run books. */
    private int batchSize = 50;

    /** Only rides created within this window are booked. */
    private Duration window = Duration.ofDays(7);

    /** First wait after a refused or failed booking; doubles per failure up to {@link #retryMax}. */
    private Duration retryBase = Duration.ofMinutes(5);

    private Duration retryMax = Duration.ofHours(6);

    /**
     * Book each ride as one Wallet journal with every party's share through the franchise service (docs/OPERATING_MODEL_DESIGN.md,
     * section 6): the posting says how the ride was paid, wallet rides settle through it, other rides are booked once paid.
     * Needs {@code franchise.sales-journal.enabled} in the franchise service. Off by default.
     */
    private boolean salesJournal = false;

    /** The currency a sale is booked in when its ride has no recorded currency (rides record theirs since V20). */
    private String currency = Money.DEFAULT_CURRENCY;
}
