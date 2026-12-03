package com.rider.admin.integration.resilience;

import com.railcab.resilient.ResilienceProfile;

import java.time.Duration;
import java.util.Map;

/** Built-in per-downstream limits; any field can be overridden under {@code rider.resilience.downstream.<name>.*}. */
public final class DownstreamDefaults {

    public static final String PAYMENT = "payment";
    public static final String RIDE = "ride";
    public static final String PRICING = "pricing";
    public static final String DISPATCH = "dispatch";
    public static final String CUSTOMER = "customer";
    public static final String NMS = "nms";
    public static final String UAM = "uam";
    public static final String DMS = "dms";
    public static final String WORKFLOW = "workflow";
    public static final String REGISTRY = "registry";
    public static final String AUDIT = "audit";
    public static final String ONBOARDING = "onboarding";

    /** Payment and Ride serve the heavier admin lists, so they get a longer per-call budget and 2 attempts. */
    private static final ResilienceProfile HEAVY = ResilienceProfile.defaults()
            .withCallTimeout(Duration.ofSeconds(12)).withMaxAttempts(2);
    private static final ResilienceProfile LIGHT = ResilienceProfile.defaults()
            .withCallTimeout(Duration.ofSeconds(8)).withMaxAttempts(3);

    private static final Map<String, ResilienceProfile> PROFILES = Map.ofEntries(
            Map.entry(PAYMENT, HEAVY),
            Map.entry(RIDE, HEAVY),
            Map.entry(PRICING, LIGHT),
            Map.entry(DISPATCH, LIGHT),
            Map.entry(CUSTOMER, LIGHT),
            Map.entry(UAM, LIGHT),
            Map.entry(DMS, LIGHT),
            Map.entry(WORKFLOW, LIGHT),
            Map.entry(REGISTRY, LIGHT),
            Map.entry(AUDIT, LIGHT),
            Map.entry(ONBOARDING, LIGHT),
            Map.entry(NMS, LIGHT.withBreaker(20, 10, 50f, Duration.ofSeconds(30))));

    private DownstreamDefaults() { }

    public static ResilienceProfile forDownstream(String name) {
        return PROFILES.getOrDefault(name, ResilienceProfile.defaults());
    }
}
