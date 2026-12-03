package com.rider.rideservice.service;

import java.time.Duration;
import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/** Fixing each finished ride's fare split once ({@code rider.split.*}). */
@Data
@Component
@ConfigurationProperties(prefix = "rider.split")
public class RideSplitProperties {

    /** How many finished rides one background run fills in. */
    private int batchSize = 50;

    /** Only rides created within this window are filled in by the background run (older ones are filled when first read). */
    private Duration window = Duration.ofDays(7);
}
