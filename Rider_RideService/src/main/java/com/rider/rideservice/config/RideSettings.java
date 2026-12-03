package com.rider.rideservice.config;

import com.railcab.configclient.ConfigClient;
import com.rider.rideservice.model.EarlyDropTimeoutAction;
import com.rider.rideservice.serviceability.DropOutsideAreaPolicy;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.Arrays;
import java.util.List;

/**
 * The ride settings the service reads at run time, with the same accessors and record types as
 * {@link RideServiceProperties}. Each returns the live value from Rider_ConfigService when live config is
 * enabled ({@code rider.config.live.enabled=true}) and the value of {@link RideServiceProperties}
 * otherwise, which is also the fallback when Config is unreachable. So behaviour is unchanged until live
 * config is switched on.
 * <p>
 * Every getter has a {@code (cityCode, tenantId)} form that reads the value for the ride's city and organization
 * (a city override wins over the organization's and the global value); a null city reads the organization/global
 * value, a null organization the current request's (MDC). The forms without arguments are for work that is not about
 * one ride (scheduled jobs) and read the global value.
 */
@Component
public class RideSettings {

    private final RideServiceProperties properties;
    private final ConfigClient configClient;

    @Autowired
    public RideSettings(RideServiceProperties properties, ObjectProvider<ConfigClient> configClient) {
        this(properties, configClient.getIfAvailable());
    }

    /** Settings backed by the properties alone, with no live config. */
    public RideSettings(RideServiceProperties properties) {
        this(properties, (ConfigClient) null);
    }

    private RideSettings(RideServiceProperties properties, ConfigClient configClient) {
        this.properties = properties;
        this.configClient = configClient;
    }

    public RideServiceProperties.Dispatch dispatch() {
        return dispatch(null, null);
    }

    /**
     * The search settings for the ride's city and organization: {@code ride.search.noDriverTimeoutSeconds} (the
     * property {@code rider.dispatch.no-driver-timeout-seconds} without live config), always clamped to 180..300 s.
     */
    public RideServiceProperties.Dispatch dispatch(String cityCode, String tenantId) {
        int fallback = properties.dispatch().noDriverTimeoutSeconds();
        int seconds = configClient == null ? fallback
                : configClient.getInt(RideSettingKeys.SEARCH_NO_DRIVER_TIMEOUT_SECONDS, cityCode, tenantId, fallback);
        return new RideServiceProperties.Dispatch(Math.clamp(seconds,
                RideSettingKeys.SEARCH_NO_DRIVER_TIMEOUT_SECONDS_MIN, RideSettingKeys.SEARCH_NO_DRIVER_TIMEOUT_SECONDS_MAX));
    }

    public RideServiceProperties.Cancellation cancellation() {
        return cancellation(null, null);
    }

    public RideServiceProperties.Cancellation cancellation(String cityCode, String tenantId) {
        if (configClient == null) {
            return properties.cancellation();
        }
        return new RideServiceProperties.Cancellation(configClient.getDecimal(RideSettingKeys.DRIVER_ARRIVING_FEE,
                cityCode, tenantId, properties.cancellation().driverArrivingFee()));
    }

    public RideServiceProperties.Sos sos() {
        return sos(null, null);
    }

    public RideServiceProperties.Sos sos(String cityCode, String tenantId) {
        if (configClient == null) {
            return properties.sos();
        }
        RideServiceProperties.Sos fallback = properties.sos();
        String ids = configClient.getString(RideSettingKeys.SOS_ESCALATION_NOTIFY_USER_IDS, cityCode, tenantId,
                String.join(",", fallback.escalationNotifyUserIds()));
        return new RideServiceProperties.Sos(
                configClient.getInt(RideSettingKeys.SOS_ESCALATION_THRESHOLD_MINUTES, cityCode, tenantId,
                        fallback.escalationThresholdMinutes()),
                parseIds(ids),
                configClient.getBoolean(RideSettingKeys.SOS_NOTIFY_CONTACTS_ON_CREATE, cityCode, tenantId,
                        Boolean.TRUE.equals(fallback.notifyContactsOnCreate())));
    }

    public RideServiceProperties.ScheduledRide scheduledRide() {
        return scheduledRide(null, null);
    }

    public RideServiceProperties.ScheduledRide scheduledRide(String cityCode, String tenantId) {
        if (configClient == null) {
            return properties.scheduledRide();
        }
        RideServiceProperties.ScheduledRide fallback = properties.scheduledRide();
        return new RideServiceProperties.ScheduledRide(
                configClient.getInt(RideSettingKeys.SCHEDULED_REMINDER_LEAD_MINUTES, cityCode, tenantId,
                        fallback.reminderLeadMinutes()),
                configClient.getInt(RideSettingKeys.SCHEDULED_MAX_ADVANCE_DAYS, cityCode, tenantId,
                        fallback.maxAdvanceDays()));
    }

    public RideServiceProperties.StartOtp startOtp() {
        return startOtp(null, null);
    }

    public RideServiceProperties.StartOtp startOtp(String cityCode, String tenantId) {
        if (configClient == null) {
            return properties.startOtp();
        }
        RideServiceProperties.StartOtp fallback = properties.startOtp();
        return new RideServiceProperties.StartOtp(
                configClient.getInt(RideSettingKeys.START_OTP_MAX_ATTEMPTS, cityCode, tenantId, fallback.maxAttempts()),
                configClient.getInt(RideSettingKeys.START_OTP_LOCKOUT_MINUTES, cityCode, tenantId,
                        fallback.lockoutMinutes()));
    }

    /**
     * {@code ride.serviceability.enforce}: whether bookings outside a LIVE city (and the other location refusals) are
     * refused. Off when live config is disabled, and off by default in the catalogue.
     */
    public boolean serviceabilityEnforced(String cityCode, String tenantId) {
        if (configClient == null) {
            return RideSettingKeys.SERVICEABILITY_ENFORCE_DEFAULT;
        }
        return configClient.getBoolean(RideSettingKeys.SERVICEABILITY_ENFORCE, cityCode, tenantId,
                RideSettingKeys.SERVICEABILITY_ENFORCE_DEFAULT);
    }

    /** {@code ride.dropOutsideArea}: what the city does with a drop point outside it; ALLOW without live config. */
    public DropOutsideAreaPolicy dropOutsideArea(String cityCode, String tenantId) {
        if (configClient == null) {
            return DropOutsideAreaPolicy.ALLOW;
        }
        return DropOutsideAreaPolicy.parse(configClient.getString(RideSettingKeys.DROP_OUTSIDE_AREA, cityCode,
                tenantId, DropOutsideAreaPolicy.ALLOW.name()));
    }

    /**
     * The arrival/completion location rules for the ride's city and organization ({@code ride.arrival.radiusMeters},
     * {@code ride.completion.radiusMeters}, {@code ride.locationCheck.enforce}, {@code ride.location.maxAgeSeconds},
     * {@code ride.locationOverride.allowed}); the catalogue defaults (enforcement off) without live config.
     */
    public TripLocationSettings tripLocation(String cityCode, String tenantId) {
        if (configClient == null) {
            return TripLocationSettings.defaults();
        }
        return new TripLocationSettings(
                configClient.getInt(RideSettingKeys.ARRIVAL_RADIUS_METERS, cityCode, tenantId,
                        RideSettingKeys.ARRIVAL_RADIUS_METERS_DEFAULT),
                configClient.getInt(RideSettingKeys.COMPLETION_RADIUS_METERS, cityCode, tenantId,
                        RideSettingKeys.COMPLETION_RADIUS_METERS_DEFAULT),
                configClient.getBoolean(RideSettingKeys.LOCATION_CHECK_ENFORCE, cityCode, tenantId,
                        RideSettingKeys.LOCATION_CHECK_ENFORCE_DEFAULT),
                configClient.getInt(RideSettingKeys.LOCATION_MAX_AGE_SECONDS, cityCode, tenantId,
                        RideSettingKeys.LOCATION_MAX_AGE_SECONDS_DEFAULT),
                configClient.getBoolean(RideSettingKeys.LOCATION_OVERRIDE_ALLOWED, cityCode, tenantId,
                        RideSettingKeys.LOCATION_OVERRIDE_ALLOWED_DEFAULT));
    }

    /** The early-drop rules ({@code ride.earlyDrop.*}) for the ride's city and organization. */
    public EarlyDropSettings earlyDrop(String cityCode, String tenantId) {
        if (configClient == null) {
            return EarlyDropSettings.defaults();
        }
        return new EarlyDropSettings(
                configClient.getInt(RideSettingKeys.EARLY_DROP_CONFIRM_TIMEOUT_SECONDS, cityCode, tenantId,
                        RideSettingKeys.EARLY_DROP_CONFIRM_TIMEOUT_SECONDS_DEFAULT),
                EarlyDropTimeoutAction.parse(configClient.getString(RideSettingKeys.EARLY_DROP_TIMEOUT_ACTION, cityCode,
                        tenantId, EarlyDropTimeoutAction.DEFAULT.name())),
                configClient.getInt(RideSettingKeys.EARLY_DROP_VOICE_CALL_AFTER_SECONDS, cityCode, tenantId,
                        RideSettingKeys.EARLY_DROP_VOICE_CALL_AFTER_SECONDS_DEFAULT));
    }

    /**
     * {@code ride.driverNearby.radiusMeters}: how close to pickup the assigned driver must come before the customer is
     * told once that the driver is nearby; the catalogue default (1000 m) without live config.
     */
    public int driverNearbyRadiusMeters(String cityCode, String tenantId) {
        if (configClient == null) {
            return RideSettingKeys.DRIVER_NEARBY_RADIUS_METERS_DEFAULT;
        }
        return configClient.getInt(RideSettingKeys.DRIVER_NEARBY_RADIUS_METERS, cityCode, tenantId,
                RideSettingKeys.DRIVER_NEARBY_RADIUS_METERS_DEFAULT);
    }

    /**
     * {@code ride.waiting.freeMinutes}: free waiting minutes after the driver arrives at pickup; the catalogue default
     * (3) without live config. Never negative.
     */
    public int waitingFreeMinutes(String cityCode, String tenantId) {
        if (configClient == null) {
            return RideSettingKeys.WAITING_FREE_MINUTES_DEFAULT;
        }
        return Math.max(0, configClient.getInt(RideSettingKeys.WAITING_FREE_MINUTES, cityCode, tenantId,
                RideSettingKeys.WAITING_FREE_MINUTES_DEFAULT));
    }

    /** The live-trip sharing rules ({@code ride.share.*}) for the ride's city and organization; sharing is off without live config. */
    public ShareLinkSettings shareLinks(String cityCode, String tenantId) {
        if (configClient == null) {
            return ShareLinkSettings.defaults();
        }
        return new ShareLinkSettings(
                configClient.getString(RideSettingKeys.SHARE_BASE_URL, cityCode, tenantId,
                        RideSettingKeys.SHARE_BASE_URL_DEFAULT),
                configClient.getInt(RideSettingKeys.SHARE_MAX_HOURS, cityCode, tenantId,
                        RideSettingKeys.SHARE_MAX_HOURS_DEFAULT),
                configClient.getInt(RideSettingKeys.SHARE_ENDED_GRACE_MINUTES, cityCode, tenantId,
                        RideSettingKeys.SHARE_ENDED_GRACE_MINUTES_DEFAULT));
    }

    private static List<String> parseIds(String commaSeparated) {
        return Arrays.stream(commaSeparated.split(","))
                .map(String::trim)
                .filter(id -> !id.isEmpty())
                .toList();
    }
}
