package com.railcab.wallet.config;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * Automatic registration of UAM applications as wallet apps ({@code railcab.wallet.auto-register-apps.*}).
 *
 * <p>A new app is registered with {@code defaultEnabled/defaultCanIssue/defaultCanConsume}; set them to false to register
 * new apps switched off. The scheduler adapter reads {@code interval-ms} and {@code initial-delay-ms} directly.
 *
 * @param enabled           default true, env {@code WALLET_AUTO_APPS_ENABLED}
 * @param defaultEnabled    default true, env {@code WALLET_AUTO_APPS_DEFAULT_ENABLED}
 * @param defaultCanIssue   default true, env {@code WALLET_AUTO_APPS_DEFAULT_CAN_ISSUE}
 * @param defaultCanConsume default true, env {@code WALLET_AUTO_APPS_DEFAULT_CAN_CONSUME}
 * @param intervalMs        default 300000 (5 minutes), env {@code WALLET_AUTO_APPS_INTERVAL_MS}
 * @param initialDelayMs    default 30000, env {@code WALLET_AUTO_APPS_INITIAL_DELAY_MS}
 * @param maxPerRun         default 50 (1 to 500), env {@code WALLET_AUTO_APPS_MAX_PER_RUN}
 * @param missCacheSeconds  default 60: a code UAM did not list is not asked about again for this long
 */
@Validated
@ConfigurationProperties(prefix = "railcab.wallet.auto-register-apps")
public record AppRegistrationProperties(Boolean enabled, Boolean defaultEnabled, Boolean defaultCanIssue,
                                        Boolean defaultCanConsume, Long intervalMs, Long initialDelayMs,
                                        @Min(1) @Max(500) Integer maxPerRun, @Min(1) Integer missCacheSeconds) {

    /** Applies the defaults. */
    public AppRegistrationProperties {
        enabled = enabled == null || enabled;
        defaultEnabled = defaultEnabled == null || defaultEnabled;
        defaultCanIssue = defaultCanIssue == null || defaultCanIssue;
        defaultCanConsume = defaultCanConsume == null || defaultCanConsume;
        intervalMs = intervalMs == null ? 300_000L : intervalMs;
        initialDelayMs = initialDelayMs == null ? 30_000L : initialDelayMs;
        maxPerRun = maxPerRun == null ? 50 : maxPerRun;
        missCacheSeconds = missCacheSeconds == null ? 60 : missCacheSeconds;
    }
}
