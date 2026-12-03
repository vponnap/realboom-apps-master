package com.rider.rideservice.service;

import java.time.Duration;
import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/** Recording direct collections (cash or UPI paid to the driver) in Rider_PaymentService ({@code rider.direct-collection.*}). */
@Data
@Component
@ConfigurationProperties(prefix = "rider.direct-collection")
public class DirectCollectionProperties {

    /** Whether the background job records collections; on by default (application.properties). */
    private boolean enabled = false;

    /** How many rides one run records. */
    private int batchSize = 50;

    /** Only rides created within this window are recorded. */
    private Duration window = Duration.ofDays(30);

    /** First wait after a refused or failed record; doubles per failure up to {@link #retryMax}. */
    private Duration retryBase = Duration.ofMinutes(1);

    private Duration retryMax = Duration.ofHours(6);

    /** The currency of a collection whose ride has no recorded currency. */
    private String currency = com.rider.rideservice.shared.Money.DEFAULT_CURRENCY;
}
