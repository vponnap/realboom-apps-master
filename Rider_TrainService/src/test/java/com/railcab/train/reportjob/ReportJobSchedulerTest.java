package com.railcab.train.reportjob;

import com.railcab.train.lock.SchedulerLock;
import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ReportJobSchedulerTest {

    private static final long LEASE = 30_000L + ReportJobConstants.LOCK_MARGIN_MS;

    private final ReportJobMaintenance maintenance = mock(ReportJobMaintenance.class);
    private final SchedulerLock lock = mock(SchedulerLock.class);
    private final ReportJobScheduler scheduler = new ReportJobScheduler(maintenance, lock,
            new ReportJobProperties(null, null, null, null, null, null, null, Duration.ofSeconds(30), null, null));

    @Test
    void skipsWhenAnotherInstanceHoldsTheLease() {
        when(lock.tryAcquire(ReportJobConstants.LOCK_NAME, LEASE)).thenReturn(false);
        scheduler.tick();
        verify(maintenance, never()).sweep();
        verify(lock, never()).release(ReportJobConstants.LOCK_NAME);
    }

    @Test
    void sweepsAndReleasesWhenTheLeaseIsTaken() {
        when(lock.tryAcquire(ReportJobConstants.LOCK_NAME, LEASE)).thenReturn(true);
        scheduler.tick();
        verify(maintenance).sweep();
        verify(lock).release(ReportJobConstants.LOCK_NAME);
    }

    @Test
    void releasesEvenWhenTheSweepThrows() {
        when(lock.tryAcquire(ReportJobConstants.LOCK_NAME, LEASE)).thenReturn(true);
        doThrow(new IllegalStateException("boom")).when(maintenance).sweep();
        scheduler.tick();
        verify(lock).release(ReportJobConstants.LOCK_NAME);
    }
}
