package com.railcab.wallet.config;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.List;

/**
 * All settings of the wallet service ({@code railcab.wallet.*}), validated at startup. Values that differ per
 * environment live here, never in constants. The JWT secret has no default: startup fails without it (see
 * {@code application.properties} and {@code JwtService}).
 *
 * @param auth             token validation
 * @param limits           business limits
 * @param holds            hold expiry job
 * @param outbox           outbox relay
 * @param reconciliation   reconciliation job
 * @param uam              Rider_UAM client
 * @param jobs             scheduled jobs switch
 * @param purchaseEnabled  whether {@code /internal/purchases} accepts purchases (v1: false)
 * @param defaultTenant    tenant when a token has no tenantId claim, and for internal callers
 * @param creditInrValue   INR value of one credit (informational in v1)
 * @param lookupMaxResults most users returned by the customer lookup
 * @param schedulerLease   lease length of the scheduled jobs
 */
@Validated
@ConfigurationProperties(prefix = "railcab.wallet")
public record WalletProperties(@Valid Auth auth, @Valid Limits limits, @Valid Holds holds, @Valid Outbox outbox,
                               @Valid Reconciliation reconciliation, @Valid Uam uam, @Valid Jobs jobs,
                               Boolean purchaseEnabled,
                               @NotBlank String defaultTenant, @Positive BigDecimal creditInrValue,
                               @Positive Integer lookupMaxResults, Duration schedulerLease, @Valid Posting posting) {

    /** Applies defaults. */
    public WalletProperties {
        auth = auth == null ? new Auth(null) : auth;
        limits = limits == null ? new Limits(null, null, null, null, null) : limits;
        holds = holds == null ? new Holds(null, null) : holds;
        outbox = outbox == null ? new Outbox(null, null, null, null) : outbox;
        reconciliation = reconciliation == null ? new Reconciliation(null) : reconciliation;
        uam = uam == null ? new Uam(null, null, null) : uam;
        jobs = jobs == null ? new Jobs(null) : jobs;
        purchaseEnabled = purchaseEnabled != null && purchaseEnabled;
        defaultTenant = defaultTenant == null || defaultTenant.isBlank() ? "default" : defaultTenant;
        creditInrValue = creditInrValue == null ? BigDecimal.ONE : creditInrValue;
        lookupMaxResults = lookupMaxResults == null ? 5 : lookupMaxResults;
        schedulerLease = schedulerLease == null ? Duration.ofMinutes(10) : schedulerLease;
        posting = posting == null ? new Posting(null) : posting;
    }

    /**
     * @param lockTimeout longest a posting waits for an account row lock held by another request (default 5s, at
     *                    least 1ms and at most {@code Posting.MAX_LOCK_TIMEOUT}); on expiry the request fails with
     *                    BUSY and nothing is posted
     */
    public record Posting(Duration lockTimeout) {
        /** Upper bound, so a typo cannot turn the timeout into an unbounded wait. */
        public static final Duration MAX_LOCK_TIMEOUT = Duration.ofMinutes(5);

        public Posting {
            lockTimeout = lockTimeout == null ? WalletConfigConstants.DEFAULT_LOCK_TIMEOUT : lockTimeout;
            if (lockTimeout.toMillis() < 1 || lockTimeout.compareTo(MAX_LOCK_TIMEOUT) > 0) {
                throw new IllegalArgumentException(
                        "railcab.wallet.posting.lock-timeout must be between 1ms and " + MAX_LOCK_TIMEOUT);
            }
        }
    }

    /** @param jwtSecret HMAC secret shared with Rider_UAM (at least 32 bytes) */
    public record Auth(String jwtSecret) {
    }

    /**
     * @param maxPerLoad           largest single agent load
     * @param maxDailyLoadPerAgent most an agent may load per UTC day
     * @param maxPerConsume        largest single consume or hold
     * @param holdTtlSeconds       default hold lifetime
     * @param maxHoldTtlSeconds    longest hold lifetime a caller may request
     */
    public record Limits(@Positive BigDecimal maxPerLoad, @Positive BigDecimal maxDailyLoadPerAgent,
                         @Positive BigDecimal maxPerConsume, @Positive Long holdTtlSeconds,
                         @Positive Long maxHoldTtlSeconds) {
        public Limits {
            maxPerLoad = maxPerLoad == null ? new BigDecimal("100000.00") : maxPerLoad;
            maxDailyLoadPerAgent = maxDailyLoadPerAgent == null ? new BigDecimal("500000.00") : maxDailyLoadPerAgent;
            maxPerConsume = maxPerConsume == null ? new BigDecimal("100000.00") : maxPerConsume;
            holdTtlSeconds = holdTtlSeconds == null ? 1800L : holdTtlSeconds;
            maxHoldTtlSeconds = maxHoldTtlSeconds == null ? 86400L : maxHoldTtlSeconds;
        }
    }

    /**
     * @param expiryIntervalMs  delay between expiry rounds
     * @param expiryBatchSize   holds released per round
     */
    public record Holds(@Positive Long expiryIntervalMs, @Positive Integer expiryBatchSize) {
        public Holds {
            expiryIntervalMs = expiryIntervalMs == null ? 60_000L : expiryIntervalMs;
            expiryBatchSize = expiryBatchSize == null ? 100 : expiryBatchSize;
        }
    }

    /**
     * @param relayEnabled    whether the relay job runs
     * @param relayIntervalMs delay between relay rounds
     * @param batchSize       events per round
     * @param maxAttempts     attempts before an event is marked FAILED
     */
    public record Outbox(Boolean relayEnabled, @Positive Long relayIntervalMs, @Positive Integer batchSize,
                         @Positive Integer maxAttempts) {
        public Outbox {
            relayEnabled = relayEnabled == null || relayEnabled;
            relayIntervalMs = relayIntervalMs == null ? 5_000L : relayIntervalMs;
            batchSize = batchSize == null ? 100 : batchSize;
            maxAttempts = maxAttempts == null ? 20 : maxAttempts;
        }
    }

    /** @param cron schedule (UTC) of the nightly reconciliation */
    public record Reconciliation(String cron) {
        public Reconciliation {
            cron = cron == null || cron.isBlank() ? "0 30 2 * * *" : cron;
        }
    }

    /**
     * @param baseUrl     Rider_UAM base URL; blank makes every lookup answer 503 (logged at startup)
     * @param callTimeout timeout of one call
     * @param maxAttempts attempts per lookup (GETs only)
     */
    public record Uam(String baseUrl, Duration callTimeout, @Positive Integer maxAttempts) {
        public Uam {
            baseUrl = baseUrl == null ? "" : baseUrl.trim();
            callTimeout = callTimeout == null ? Duration.ofSeconds(3) : callTimeout;
            maxAttempts = maxAttempts == null ? 2 : maxAttempts;
        }
    }

    /** @param enabled whether the hold-expiry and reconciliation jobs run */
    public record Jobs(Boolean enabled) {
        public Jobs {
            enabled = enabled == null || enabled;
        }
    }
}
