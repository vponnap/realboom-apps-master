package com.rider.rideservice.config;

import com.rider.rideservice.model.EarlyDropTimeoutAction;

/**
 * The early-drop rules of one ride's city and organization (see {@link RideSettings#earlyDrop}).
 *
 * @param confirmTimeoutSeconds  how long the customer has to answer ({@code ride.earlyDrop.confirmTimeoutSeconds})
 * @param timeoutAction          what an unanswered request turns into ({@code ride.earlyDrop.timeoutAction})
 * @param voiceCallAfterSeconds  when the automated confirmation call is placed after the request
 *                               ({@code ride.earlyDrop.voiceCallAfterSeconds}); 0 or less means no call
 */
public record EarlyDropSettings(int confirmTimeoutSeconds, EarlyDropTimeoutAction timeoutAction,
                                int voiceCallAfterSeconds) {

    /** Rules with the catalogue's default confirmation-call delay. */
    public EarlyDropSettings(int confirmTimeoutSeconds, EarlyDropTimeoutAction timeoutAction) {
        this(confirmTimeoutSeconds, timeoutAction, RideSettingKeys.EARLY_DROP_VOICE_CALL_AFTER_SECONDS_DEFAULT);
    }

    /** The catalogue defaults, used when live config is off. */
    public static EarlyDropSettings defaults() {
        return new EarlyDropSettings(RideSettingKeys.EARLY_DROP_CONFIRM_TIMEOUT_SECONDS_DEFAULT,
                EarlyDropTimeoutAction.DEFAULT, RideSettingKeys.EARLY_DROP_VOICE_CALL_AFTER_SECONDS_DEFAULT);
    }

    /** True when an unanswered request gets a confirmation call. */
    public boolean voiceCallEnabled() {
        return voiceCallAfterSeconds > 0;
    }
}
