package com.rider.paymentservice.config;

import java.time.Duration;
import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * {@code app.driver-split.*}: the job that completes driver payment records still waiting for their ride's fare split
 * (PENDING_SPLIT). There is no fee percentage here on purpose: the commission comes only from the ride's stored split.
 */
@Component
@ConfigurationProperties(prefix = "app.driver-split")
@Getter
@Setter
public class DriverSplitRetryProperties {

    /** How many pending records one run picks up (oldest first). */
    private int batchSize = 50;

    /** Only records created within this window are retried; older ones stay pending for a person to look at. */
    private Duration window = Duration.ofDays(7);
}
