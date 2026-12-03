package com.railcab.train.reconciliation;

import com.railcab.train.lock.SchedulerLock;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ReconciliationJobTest {

    private final TrainReconciliationService service = mock(TrainReconciliationService.class);
    private final SchedulerLock lock = mock(SchedulerLock.class);
    private final SimpleMeterRegistry registry = new SimpleMeterRegistry();
    private final ReconciliationJob job = new ReconciliationJob(service, lock, new ReconciliationMetrics(registry), 60_000);

    @Test
    void skipsWhenAnotherInstanceHoldsTheLease() {
        when(service.isRunning()).thenReturn(true);
        when(lock.tryAcquire("train-reconciliation", 180_000L)).thenReturn(false);
        job.tick();
        verify(service, never()).runCycle();
        verify(lock, never()).release("train-reconciliation");
        assertThat(registry.counter("train.reconciliation.skipped_runs").count()).isEqualTo(1.0);
    }

    @Test
    void runsAndReleasesWhenLeaseTaken() {
        when(service.isRunning()).thenReturn(true);
        when(lock.tryAcquire("train-reconciliation", 180_000L)).thenReturn(true);
        job.tick();
        verify(service).runCycle();
        verify(lock).release("train-reconciliation");
    }

    @Test
    void releasesEvenWhenTheCycleThrows() {
        when(service.isRunning()).thenReturn(true);
        when(lock.tryAcquire("train-reconciliation", 180_000L)).thenReturn(true);
        org.mockito.Mockito.doThrow(new IllegalStateException("boom")).when(service).runCycle();
        job.tick();
        verify(lock).release("train-reconciliation");
    }

    @Test
    void doesNothingWhenPausedOrDisabled() {
        when(service.isRunning()).thenReturn(false);
        job.tick();
        verify(lock, never()).tryAcquire("train-reconciliation", 180_000L);
        verify(service, never()).runCycle();
    }
}
