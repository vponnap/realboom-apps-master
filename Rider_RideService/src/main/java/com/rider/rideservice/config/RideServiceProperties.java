package com.rider.rideservice.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.math.BigDecimal;

/**
 * Ride-service-owned tunables. All overridable via env vars per the property names below.
 */
@ConfigurationProperties(prefix = "rider")
public record RideServiceProperties(Dispatch dispatch, Cancellation cancellation, Sos sos,
                                    ScheduledRide scheduledRide, StartOtp startOtp) {

    public RideServiceProperties {
        if (dispatch == null) dispatch = new Dispatch(RideSettingKeys.SEARCH_NO_DRIVER_TIMEOUT_SECONDS_DEFAULT);
        if (cancellation == null) cancellation = new Cancellation(new BigDecimal("50.00"));
        if (sos == null) sos = new Sos(10, java.util.List.of(), Boolean.TRUE);
        if (scheduledRide == null) scheduledRide = new ScheduledRide(30, 30);
        if (startOtp == null) startOtp = new StartOtp(5, 10);
    }

    /**
     * rider.dispatch.no-driver-timeout-seconds: how long a SEARCHING ride waits for a driver before it ends as NO_DRIVER;
     * not positive means the default (240).
     */
    public record Dispatch(int noDriverTimeoutSeconds) {
        public Dispatch {
            if (noDriverTimeoutSeconds <= 0) noDriverTimeoutSeconds = RideSettingKeys.SEARCH_NO_DRIVER_TIMEOUT_SECONDS_DEFAULT;
        }
    }

    /** rider.cancellation.driver-arriving-fee — HLD §3.2 cancellation-fee policy */
    public record Cancellation(BigDecimal driverArrivingFee) {
        public Cancellation {
            if (driverArrivingFee == null || driverArrivingFee.signum() < 0) driverArrivingFee = new BigDecimal("50.00");
        }
    }

    /**
     * rider.sos.escalation-threshold-minutes, rider.sos.escalation-notify-user-ids,
     * rider.sos.notify-contacts-on-create (alert the customer's emergency contact the moment an SOS is raised).
     */
    public record Sos(int escalationThresholdMinutes, java.util.List<String> escalationNotifyUserIds,
                      Boolean notifyContactsOnCreate) {
        public Sos {
            if (escalationThresholdMinutes <= 0) escalationThresholdMinutes = 10;
            if (escalationNotifyUserIds == null) escalationNotifyUserIds = java.util.List.of();
            if (notifyContactsOnCreate == null) notifyContactsOnCreate = Boolean.TRUE;
        }
    }

    /**
     * rider.scheduled-ride.reminder-lead-minutes (how long before pickup the rider is reminded),
     * rider.scheduled-ride.max-advance-days (how far ahead a ride may be rescheduled).
     */
    public record ScheduledRide(int reminderLeadMinutes, int maxAdvanceDays) {
        public ScheduledRide {
            if (reminderLeadMinutes <= 0) reminderLeadMinutes = 30;
            if (maxAdvanceDays <= 0) maxAdvanceDays = 30;
        }
    }

    /** rider.start-otp.max-attempts, rider.start-otp.lockout-minutes — wrong-OTP brute-force guard. */
    public record StartOtp(int maxAttempts, int lockoutMinutes) {
        public StartOtp {
            if (maxAttempts <= 0) maxAttempts = 5;
            if (lockoutMinutes <= 0) lockoutMinutes = 10;
        }
    }
}
