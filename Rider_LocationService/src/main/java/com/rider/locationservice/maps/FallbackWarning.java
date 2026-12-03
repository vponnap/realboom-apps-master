package com.rider.locationservice.maps;

import org.slf4j.Logger;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Logs "the configured maps provider failed, the free one answered" at most once per interval, so a misconfigured
 * Google key is visible in the logs without writing one line per request. Thread-safe; one instance per fallback kind.
 */
public final class FallbackWarning {

    private final Logger log;
    private final Clock clock;
    private final Duration interval;
    private final AtomicReference<Instant> lastLogged = new AtomicReference<>();

    public FallbackWarning(Logger log, Clock clock, Duration interval) {
        this.log = log;
        this.clock = clock;
        this.interval = interval;
    }

    /** One warning per interval: {@code what} names the call, {@code reason} what went wrong (never a URL with a key). */
    public void warn(String what, String reason) {
        Instant now = clock.instant();
        Instant previous = lastLogged.get();
        if (previous != null && now.isBefore(previous.plus(interval))) {
            return;
        }
        if (lastLogged.compareAndSet(previous, now)) {
            log.warn("{} unavailable, answering from the free provider: {} (logged at most once per {}s)",
                    what, reason, interval.toSeconds());
        }
    }
}
