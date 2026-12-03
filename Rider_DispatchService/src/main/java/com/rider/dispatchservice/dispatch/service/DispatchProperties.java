package com.rider.dispatchservice.dispatch.service;

import com.rider.dispatchservice.dispatch.model.DispatchMode;
import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/** Same property names/defaults as the monolith's booking.service.DispatchProperties, plus retry controls. */
@Data
@Component
@ConfigurationProperties(prefix = "rider.dispatch")
public class DispatchProperties {
    /** Number of top-ranked drivers offered a ride simultaneously per dispatch round. */
    private int batchSize = 3;
    /** Max effective distance (km) a driver's acceptance rate can add/subtract when ranking. */
    private double acceptanceRateInfluenceKm = 2.0;
    /**
     * A ride with no driver found within this long is considered abandoned by dispatch.
     * The Ride service (not this one) owns actually auto-cancelling the ride; this
     * property is kept for parity with the monolith and for any future
     * dispatch-side alerting on stalled searches.
     */
    private int noDriverTimeoutMinutes = 8;
    /**
     * How long a single batch offer stays open before it is considered expired. The live offer carries
     * {@code offerTtlSeconds} and {@code expiresAt} so the driver app counts down to the same instant.
     */
    private int offerTtlSeconds = 20;
    /** BROADCAST offers to {@code batchSize} drivers at once; SEQUENTIAL offers to one driver at a time. */
    private DispatchMode mode = DispatchMode.BROADCAST;
    /**
     * Maximum number of offer rounds per ride before the search is declared exhausted. High enough that, with
     * 20-second offers and 10-second empty-round retries, rounds keep going until the Ride service ends the search
     * ({@code ride.search.noDriverTimeoutSeconds}, at most 300 s).
     */
    private int maxRounds = 30;
    /**
     * Overall search deadline in seconds. Kept at or above the Ride service's no-driver timeout
     * ({@code ride.search.noDriverTimeoutSeconds}, 180 to 300 s): the Ride service decides when a search failed
     * (NO_DRIVER) and dispatch keeps offering until then; the ride-ended event then withdraws the open offers.
     */
    private int searchDeadlineSeconds = 420;
    /** Wait before retrying when a round found no eligible driver at all. */
    private int emptyRoundRetrySeconds = 10;
    /**
     * Optional NMS event key sent to drivers whose offer was withdrawn because another driver
     * accepted. Blank (default) sends nothing: NMS has no suitable template today.
     */
    private String withdrawnNotificationEvent = "";
    /**
     * How far back the offer sweep looks, in minutes. An offer older than this is never expired and its driver stays
     * OFFERED, so keep it longer than any sweeper outage you expect.
     */
    private int offerSweepWindowMinutes = 360;
    /**
     * Most candidates asked of the Location service per radius (nearest first), on top of the drivers already offered
     * the ride. When the answer is cut there and too few eligible drivers are left, Location is asked again with a
     * larger limit (see DispatchConstants.CANDIDATE_LIMIT_MAX_ASKS). 0 asks for all of them.
     */
    private int candidateLimit = 500;

    /** Batch size actually used: 1 in SEQUENTIAL mode, otherwise {@code batchSize} (minimum 1). */
    public int effectiveBatchSize() {
        return mode == DispatchMode.SEQUENTIAL ? 1 : Math.max(1, batchSize);
    }
}
