package com.railcab.train.reportjob;

import com.railcab.train.reportjob.persistence.ReportJob;
import com.railcab.train.reportjob.repository.ReportJobRepository;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ReportJobMaintenanceTest {

    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-10-09T10:00:00Z"), ZoneOffset.UTC);
    private static final OffsetDateTime NOW = OffsetDateTime.now(CLOCK);

    private final ReportJobRepository jobs = mock(ReportJobRepository.class);
    private final ReportJobDispatcher dispatcher = mock(ReportJobDispatcher.class);
    private final ReportJobProperties properties = new ReportJobProperties(null, null, null, Duration.ofHours(1),
            Duration.ofDays(7), Duration.ofMinutes(15), Duration.ofSeconds(30), null, 10, null);
    private final ReportJobMaintenance maintenance = new ReportJobMaintenance(jobs, dispatcher, properties, CLOCK);

    private static ReportJob job(long id, ReportJobStatus status) {
        ReportJob job = new ReportJob();
        job.setId(id);
        job.setStatus(status);
        return job;
    }

    @Test
    void aRunningJobWithoutAWorkerIsFailed() {
        ReportJob stale = job(1, ReportJobStatus.RUNNING);
        when(jobs.findByStatusUpdatedBefore(ReportJobStatus.RUNNING, NOW.minusMinutes(15), 10)).thenReturn(List.of(stale));

        maintenance.sweep();

        verify(jobs).save(stale);
        assertThat(stale.getStatus()).isEqualTo(ReportJobStatus.FAILED);
        assertThat(stale.getFailureReason()).isEqualTo(ReportJobConstants.INTERRUPTED_FAILURE);
        assertThat(stale.getExpiresAt()).isEqualTo(NOW.plusHours(1));
    }

    @Test
    void queuedJobsAreDispatchedUntilTheWorkersAreFull() {
        when(jobs.findByStatusUpdatedBefore(ReportJobStatus.QUEUED, NOW.minusSeconds(30), 10))
                .thenReturn(List.of(job(1, ReportJobStatus.QUEUED), job(2, ReportJobStatus.QUEUED),
                        job(3, ReportJobStatus.QUEUED)));
        when(dispatcher.dispatch(1)).thenReturn(true);
        when(dispatcher.dispatch(2)).thenReturn(false);

        maintenance.sweep();

        verify(dispatcher).dispatch(1);
        verify(dispatcher).dispatch(2);
        verify(dispatcher, never()).dispatch(3);
    }

    @Test
    void finishedJobsPastRetentionLoseTheirFileAndExpire() {
        ReportJob due = job(4, ReportJobStatus.COMPLETED);
        when(jobs.findDueForExpiry(NOW, 10)).thenReturn(List.of(due));

        maintenance.sweep();

        verify(jobs).deleteResult(4L);
        verify(jobs).save(due);
        assertThat(due.getStatus()).isEqualTo(ReportJobStatus.EXPIRED);
    }

    @Test
    void oldExpiredRowsArePurged() {
        when(jobs.findByStatusUpdatedBefore(ReportJobStatus.EXPIRED, NOW.minusDays(7), 10))
                .thenReturn(List.of(job(5, ReportJobStatus.EXPIRED)));

        maintenance.sweep();

        verify(jobs).deleteById(5L);
    }

    @Test
    void oneFailingJobDoesNotStopTheRestOfTheSweep() {
        ReportJob first = job(6, ReportJobStatus.COMPLETED);
        ReportJob second = job(7, ReportJobStatus.COMPLETED);
        when(jobs.findDueForExpiry(NOW, 10)).thenReturn(List.of(first, second));
        doThrow(new IllegalStateException("db")).when(jobs).deleteResult(6L);

        maintenance.sweep();

        verify(jobs).deleteResult(7L);
        assertThat(second.getStatus()).isEqualTo(ReportJobStatus.EXPIRED);
        verify(jobs, never()).save(first);
        verify(jobs, never()).findByStatusUpdatedBefore(eq(ReportJobStatus.COMPLETED), any(), anyInt());
    }
}
