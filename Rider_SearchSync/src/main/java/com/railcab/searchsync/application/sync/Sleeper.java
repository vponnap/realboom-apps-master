package com.railcab.searchsync.application.sync;

import java.time.Duration;

/** Waits between retries; injectable so tests do not sleep. */
@FunctionalInterface
public interface Sleeper {

    /** Sleeps for the duration. */
    void sleep(Duration duration) throws InterruptedException;

    /** The real thing. */
    Sleeper SYSTEM = duration -> Thread.sleep(duration.toMillis());
}
