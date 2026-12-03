package com.rider.rideservice.admin.trend;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Each trigger runs its part of the rollup, and a database failure skips the round instead of killing the scheduler. */
class RideTrendJobTest {

    private final RideTrendService service = mock(RideTrendService.class);
    private final RideTrendJob job = new RideTrendJob(service);

    @Test
    void eachTriggerRunsItsPartOfTheRollup() {
        job.recent();
        job.nightly();
        job.backfill();

        verify(service).rebuildRecent();
        verify(service).rebuildAll();
        verify(service).backfillIfNeeded();
    }

    @Test
    void aFailingRunIsLoggedAndSkipped() {
        when(service.rebuildRecent()).thenThrow(new IllegalStateException("db down"));
        when(service.rebuildAll()).thenThrow(new IllegalStateException("db down"));
        when(service.backfillIfNeeded()).thenThrow(new IllegalStateException("db down"));

        assertThatCode(() -> {
            job.recent();
            job.nightly();
            job.backfill();
        }).doesNotThrowAnyException();
    }
}
