package com.railcab.wallet.application;

import java.time.Duration;

/**
 * Settings of the automatic wallet-app registration, built from {@code railcab.wallet.auto-register-apps.*} by the
 * configuration layer.
 *
 * @param enabled           whether UAM applications are registered automatically
 * @param defaultEnabled    {@code enabled} flag of a newly registered app
 * @param defaultCanIssue   {@code can_issue} flag of a newly registered app
 * @param defaultCanConsume {@code can_consume} flag of a newly registered app
 * @param maxPerRun         most apps created by one scheduled run
 * @param missCacheTtl      how long an unknown code that UAM did not list is not asked about again
 */
public record AppRegistrationPolicy(boolean enabled, boolean defaultEnabled, boolean defaultCanIssue,
                                    boolean defaultCanConsume, int maxPerRun, Duration missCacheTtl) {

    /** @return a policy that registers nothing */
    public static AppRegistrationPolicy off() {
        return new AppRegistrationPolicy(false, true, true, true, 50, Duration.ofMinutes(1));
    }

    /** @return a policy with the documented defaults */
    public static AppRegistrationPolicy defaults() {
        return new AppRegistrationPolicy(true, true, true, true, 50, Duration.ofMinutes(1));
    }
}
