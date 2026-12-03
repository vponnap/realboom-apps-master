package com.railcab.train.reportjob;

import com.railcab.train.common.TrainException;
import com.railcab.train.reportjob.persistence.ReportJob;
import com.railcab.train.reportjob.repository.ReportJobRepository;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ReportJobRunnerTest {

    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-10-09T10:00:00Z"), ZoneOffset.UTC);

    private final ReportJobRepository jobs = mock(ReportJobRepository.class);
    private final ReportJobRenderer renderer = mock(ReportJobRenderer.class);
    private final ReportJobProperties properties =
            new ReportJobProperties(null, null, null, Duration.ofHours(2), null, null, null, null, null, 10);
    private final ReportJobRunner runner = new ReportJobRunner(jobs, renderer, properties, CLOCK);

    private ReportJob running() {
        ReportJob job = new ReportJob();
        job.setId(3L);
        job.setKind(ReportJobKind.PERFORMANCE);
        job.setFormat(ReportJobFormat.CSV);
        job.setFromDate(LocalDate.parse("2026-09-01"));
        job.setToDate(LocalDate.parse("2026-09-30"));
        job.setGrouping("monthly");
        job.setStatus(ReportJobStatus.RUNNING);
        when(jobs.claim(anyLong(), any(OffsetDateTime.class))).thenReturn(true);
        when(jobs.findById(3L)).thenReturn(Optional.of(job));
        return job;
    }

    @Test
    void aJobAnotherWorkerOwnsIsLeftAlone() {
        when(jobs.claim(anyLong(), any(OffsetDateTime.class))).thenReturn(false);
        runner.run(3);
        verify(renderer, never()).render(any());
        verify(jobs, never()).save(any());
    }

    @Test
    void successStoresTheFileAndCompletesTheJob() {
        ReportJob job = running();
        when(renderer.render(job)).thenReturn(new byte[]{1, 2, 3});

        runner.run(3);

        verify(jobs).saveResult(3L, new byte[]{1, 2, 3});
        verify(jobs).save(job);
        assertThat(job.getStatus()).isEqualTo(ReportJobStatus.COMPLETED);
        assertThat(job.getResultSizeBytes()).isEqualTo(3L);
        assertThat(job.getResultFileName()).isEqualTo("train-report-performance-2026-09-01-2026-09-30.csv");
        assertThat(job.getResultContentType()).isEqualTo("text/csv; charset=utf-8");
        assertThat(job.getExpiresAt()).isEqualTo(OffsetDateTime.now(CLOCK).plusHours(2));
    }

    @Test
    void aDomainErrorFailsTheJobWithItsMessage() {
        ReportJob job = running();
        when(renderer.render(job)).thenThrow(new TrainException("Invalid date"));

        runner.run(3);

        assertThat(job.getStatus()).isEqualTo(ReportJobStatus.FAILED);
        assertThat(job.getFailureReason()).isEqualTo("Invalid date");
        verify(jobs, never()).saveResult(anyLong(), any());
    }

    @Test
    void anUnexpectedErrorFailsTheJobWithAGenericReason() {
        ReportJob job = running();
        when(renderer.render(job)).thenThrow(new IllegalStateException("secret internals"));

        runner.run(3);

        assertThat(job.getStatus()).isEqualTo(ReportJobStatus.FAILED);
        assertThat(job.getFailureReason()).isEqualTo(ReportJobConstants.GENERIC_FAILURE);
        assertThat(job.getExpiresAt()).isNotNull();
    }

    @Test
    void anOversizedResultIsNotStored() {
        ReportJob job = running();
        when(renderer.render(job)).thenReturn(new byte[11]);

        runner.run(3);

        assertThat(job.getStatus()).isEqualTo(ReportJobStatus.FAILED);
        assertThat(job.getFailureReason()).isEqualTo(ReportJobConstants.TOO_LARGE_FAILURE);
        verify(jobs, never()).saveResult(anyLong(), any());
    }

    @Test
    void aPersistenceFailureNeverEscapesTheWorker() {
        when(jobs.claim(anyLong(), any(OffsetDateTime.class))).thenThrow(new IllegalStateException("db down"));
        runner.run(3);
        verify(renderer, never()).render(any());
    }
}
