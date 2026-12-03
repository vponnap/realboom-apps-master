package com.rider.rideservice.activeride;

import com.rider.rideservice.model.RideStatus;

import java.util.EnumSet;
import java.util.Set;

/** Fixed values of the active-ride lookup and its short cache. */
public final class ActiveRideConstants {

    /** Statuses in which a ride is the driver's active ride (assigned through the trip itself). */
    public static final Set<RideStatus> ACTIVE_STATUSES = EnumSet.of(
            RideStatus.DRIVER_ASSIGNED,
            RideStatus.DRIVER_ACCEPTED,
            RideStatus.DRIVER_ARRIVING,
            RideStatus.DRIVER_AT_PICKUP,
            RideStatus.RIDE_STARTED,
            RideStatus.EARLY_DROP_REQUESTED);

    /** Redis key of a ride's access snapshot: {@code ride:access:{rideId}}. */
    public static final String RIDE_ACCESS_KEY_PREFIX = "ride:access:";

    /** Redis hash of a driver's active ride per caller scope: {@code ride:driver-active:{driverId}}. */
    public static final String DRIVER_ACTIVE_KEY_PREFIX = "ride:driver-active:";

    /** Separator inside cached values; never part of an id, status or organization code. */
    public static final String VALUE_SEPARATOR = "|";
    public static final String VALUE_SEPARATOR_REGEX = "\\|";
    /** Number of fields of a cached ride access snapshot (see {@code ActiveRideCache}). */
    public static final int RIDE_ACCESS_FIELDS = 8;

    /** Caller-scope field names of the driver hash: unrestricted, and a caller with no organization. */
    public static final String SCOPE_UNRESTRICTED = "*";
    public static final String SCOPE_NO_TENANT = "-";

    /** Lifecycle event metadata keys that name a driver whose active ride changed. */
    public static final String METADATA_DRIVER_ID = "driverId";
    public static final String METADATA_PREVIOUS_DRIVER_ID = "previousDriverId";

    private ActiveRideConstants() {
    }
}
