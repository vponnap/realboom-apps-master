package com.rider.rideservice.operator;

import java.time.Duration;
import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/** Choosing the operator of a ride at booking ({@code rider.operator.*}); see docs/OPERATING_MODEL_DESIGN.md, section 4. */
@Data
@Component
@ConfigurationProperties(prefix = "rider.operator")
public class RideOperatorProperties {

    /**
     * Off (the default): rides are booked with no operator, as before. Switch on per environment once its pipeline points
     * {@code services.uam.base-url} and {@code services.franchise.base-url} at the real services.
     */
    private boolean enabled = false;

    /** The ride application's code in UAM and Rider_FranchiseService (franchises are opened per application). */
    private String applicationCode = "BESTRIDE_RIDER_APP";

    /** How long an organization's model is reused before UAM is asked again. */
    private Duration modelCacheTtl = Duration.ofSeconds(60);

    /** How long a cached model may still be used while UAM cannot answer, so a short UAM outage does not stop bookings. */
    private Duration modelStaleTtl = Duration.ofMinutes(15);

    /** Most organizations whose model is cached; the cache starts over when it would grow past this. */
    private int maxCachedOrganizations = 1000;
}
