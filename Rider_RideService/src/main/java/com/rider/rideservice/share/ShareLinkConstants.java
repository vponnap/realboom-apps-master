package com.rider.rideservice.share;

import com.rider.rideservice.model.RideStatus;

import java.time.Duration;
import java.util.EnumSet;
import java.util.Set;

/** Fixed values of live trip sharing (contract section 7.4). Header, path and event names are API: never rename them. */
public final class ShareLinkConstants {

    /** Statuses in which a ride can be shared and is shown live (see {@link #ENDED_STATUSES} for when links end). */
    public static final Set<RideStatus> TRACKABLE_STATUSES = EnumSet.of(
            RideStatus.DRIVER_ASSIGNED, RideStatus.DRIVER_ACCEPTED, RideStatus.DRIVER_ARRIVING,
            RideStatus.DRIVER_AT_PICKUP, RideStatus.RIDE_STARTED, RideStatus.EARLY_DROP_REQUESTED);

    /**
     * Statuses in which the ride is over for good: the share links end (ENDED for the grace, then gone). A ride that is
     * merely not trackable right now (back to SEARCHING after a decline or a driver release, CREATED, SCHEDULED) keeps
     * its links: they show it live again once the next driver is assigned.
     */
    public static final Set<RideStatus> ENDED_STATUSES = EnumSet.of(
            RideStatus.RIDE_COMPLETED, RideStatus.PAYMENT_PENDING, RideStatus.PAYMENT_COMPLETED, RideStatus.CLOSED,
            RideStatus.PAYMENT_FAILED, RideStatus.CANCELLED, RideStatus.EXPIRED, RideStatus.NO_DRIVER);

    /** Statuses before the pickup: the ETA is to the pickup point; after it, to the drop point. */
    public static final Set<RideStatus> BEFORE_PICKUP_STATUSES = EnumSet.of(
            RideStatus.DRIVER_ASSIGNED, RideStatus.DRIVER_ACCEPTED, RideStatus.DRIVER_ARRIVING,
            RideStatus.DRIVER_AT_PICKUP);

    /** Header carrying the share token on the public read (the token travels after '#' in the link, never in a URL). */
    public static final String SHARE_TOKEN_HEADER = "X-Share-Token";

    /** The link is {@code {ride.share.baseUrl}} + this + the token. */
    public static final String TRACK_FRAGMENT = "/track#";

    /** {@code status} of the public answer once the ride stopped being trackable. */
    public static final String STATUS_ENDED = "ENDED";

    /** Random bytes in a share token (256 bits), base64url without padding. */
    public static final int TOKEN_BYTES = 32;

    /** Most active links one ride may have; creating one more revokes the oldest. */
    public static final int MAX_ACTIVE_LINKS_PER_RIDE = 10;

    /** Average city speed for the coarse ETA on the tracking page. */
    public static final double ETA_AVERAGE_SPEED_KMH = 25.0;

    /** Redis cache of the driver's display info for the tracking page: {@code ride:share:driver:{tenant}:{driverId}}. */
    public static final String DRIVER_CACHE_KEY_PREFIX = "ride:share:driver:";
    public static final String DRIVER_CACHE_NO_TENANT = "-";
    public static final Duration DRIVER_CACHE_TTL = Duration.ofMinutes(10);

    /** Domain audit events (written to the ride lifecycle log, which fans out to Kafka). */
    public static final String AUDIT_LINK_CREATED = "RIDE_SHARE_LINK_CREATED";
    public static final String AUDIT_LINK_REVOKED = "RIDE_SHARE_LINK_REVOKED";
    public static final String META_LINK_ID = "linkId";
    public static final String META_EXPIRES_AT = "expiresAt";
    public static final String META_RIDE_STATUS = "rideStatus";
    public static final String META_REVOKED_COUNT = "revokedLinks";

    /** Response headers of the public read. */
    public static final String CACHE_CONTROL_NO_STORE = "no-store";
    public static final String ROBOTS_HEADER = "X-Robots-Tag";
    public static final String ROBOTS_NOINDEX = "noindex, nofollow";

    private ShareLinkConstants() {
    }
}
