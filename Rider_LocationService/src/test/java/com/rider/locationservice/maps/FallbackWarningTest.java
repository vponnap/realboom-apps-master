package com.rider.locationservice.maps;

import org.junit.jupiter.api.Test;
import org.slf4j.Logger;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.concurrent.atomic.AtomicReference;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

/** The provider-fallback warning is written at most once per interval, never once per request. */
class FallbackWarningTest {

    @Test
    void warnsOncePerIntervalAndAgainAfterIt() {
        Logger log = mock(Logger.class);
        AtomicReference<Instant> now = new AtomicReference<>(Instant.parse("2026-11-09T10:00:00Z"));
        Clock clock = new Clock() {
            @Override public ZoneOffset getZone() { return ZoneOffset.UTC; }
            @Override public Clock withZone(java.time.ZoneId zone) { return this; }
            @Override public Instant instant() { return now.get(); }
        };
        FallbackWarning warning = new FallbackWarning(log, clock, Duration.ofMinutes(1));

        warning.warn("Google place search", "HTTP 403");
        warning.warn("Google place search", "HTTP 403");
        now.set(now.get().plusSeconds(59));
        warning.warn("Google place search", "HTTP 403");
        verify(log, times(1)).warn(anyString(), any(), any(), any());

        now.set(now.get().plusSeconds(2));
        warning.warn("Google place search", "HTTP 403");
        verify(log, times(2)).warn(anyString(), any(), any(), any());
    }
}
