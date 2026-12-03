package com.rider.locationservice.location.heartbeat;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/** Settings for the stale-driver (lost heartbeat) sweeper. */
@Data
@Component
@ConfigurationProperties(prefix = "rider.location.heartbeat")
public class HeartbeatProperties {
    /** Master switch for the sweeper. */
    private boolean enabled = true;
    /** A driver whose last ping is older than this many seconds is considered silent. */
    private int staleAfterSeconds = 180;
    /** Time between sweeps, in milliseconds. */
    private long sweepIntervalMs = 30000;
    /** Maximum number of silent drivers handled per sweep. */
    private int batchLimit = 500;
}
