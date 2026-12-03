package com.rider.admin.integration.resilience;

import com.railcab.resilient.ResilienceProfile;
import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.HashMap;
import java.util.Map;

/**
 * {@code rider.resilience.downstream.<payment|ride|pricing|dispatch|customer|nms|uam|dms|workflow|registry>.*}. Every field is
 * optional; an unset field keeps the {@link DownstreamDefaults} value.
 */
@Component
@ConfigurationProperties(prefix = "rider.resilience")
@Getter
@Setter
public class AdminResilienceProperties {

    private Map<String, Settings> downstream = new HashMap<>();

    @Getter
    @Setter
    public static class Settings {
        private Long callTimeoutMs;
        private Integer maxAttempts;
        private Integer maxConcurrentCalls;
        private Integer breakerWindowSize;
        private Integer breakerMinimumCalls;
        private Float breakerFailureRatePercent;
        private Long breakerOpenSeconds;
    }

    public ResilienceProfile profileFor(String name) {
        ResilienceProfile p = DownstreamDefaults.forDownstream(name);
        Settings s = downstream.get(name);
        if (s == null) {
            return p;
        }
        if (s.callTimeoutMs != null) p = p.withCallTimeout(Duration.ofMillis(s.callTimeoutMs));
        if (s.maxAttempts != null) p = p.withMaxAttempts(s.maxAttempts);
        if (s.maxConcurrentCalls != null) p = p.withMaxConcurrentCalls(s.maxConcurrentCalls);
        if (s.breakerWindowSize != null || s.breakerMinimumCalls != null
                || s.breakerFailureRatePercent != null || s.breakerOpenSeconds != null) {
            p = p.withBreaker(
                    s.breakerWindowSize != null ? s.breakerWindowSize : p.breakerWindowSize(),
                    s.breakerMinimumCalls != null ? s.breakerMinimumCalls : p.breakerMinimumCalls(),
                    s.breakerFailureRatePercent != null ? s.breakerFailureRatePercent : p.breakerFailureRatePercent(),
                    s.breakerOpenSeconds != null ? Duration.ofSeconds(s.breakerOpenSeconds) : p.breakerOpenDuration());
        }
        return p;
    }
}
