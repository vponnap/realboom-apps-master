package com.railcab.train.reportjob;

import com.railcab.train.common.TrainException;
import com.railcab.train.reportjob.dto.ReportJobDownload;
import com.railcab.train.reportjob.dto.ReportJobItem;
import com.railcab.train.reportjob.dto.SubmitReportJobRequest;
import com.railcab.train.reportjob.persistence.ReportJob;
import com.railcab.train.reportjob.repository.ReportJobRepository;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpStatus;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ReportJobServiceTest {

    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-10-09T10:00:00Z"), ZoneOffset.UTC);

    private final ReportJobRepository jobs = mock(ReportJobRepository.class);
    private final ReportJobDispatcher dispatcher = mock(ReportJobDispatcher.class);
    private final ReportJobProperties properties =
            new ReportJobProperties(null, null, 2, null, null, null, null, null, null, null);
    private final ReportJobService service = new ReportJobService(jobs, dispatcher, properties, CLOCK);

    private static SubmitReportJobRequest request(String kind, String format, String from, String to, String grouping) {
        return new SubmitReportJobRequest(kind, format, from, to, grouping);
    }

    private static ReportJob job(long id, String owner, ReportJobStatus status) {
        ReportJob job = new ReportJob();
        job.setId(id);
        job.setKind(ReportJobKind.TDR);
        job.setFormat(ReportJobFormat.CSV);
        job.setFromDate(LocalDate.parse("2026-09-01"));
        job.setToDate(LocalDate.parse("2026-09-30"));
        job.setGrouping("monthly");
        job.setRequestedBy(owner);
        job.setStatus(status);
        job.setCreatedAt(OffsetDateTime.now(CLOCK));
        job.setUpdatedAt(OffsetDateTime.now(CLOCK));
        return job;
    }

    private void saveAssignsId() {
        when(jobs.save(any(ReportJob.class))).thenAnswer(call -> {
            ReportJob saved = call.getArgument(0);
            saved.setId(7L);
            return saved;
        });
    }

    @Test
    void submitQueuesTheJobWithResolvedDefaultsAndStartsIt() {
        saveAssignsId();
        when(dispatcher.dispatch(7L)).thenReturn(true);

        ReportJobItem item = service.submit(request("class-distribution", null, null, null, null), "u1");

        ArgumentCaptor<ReportJob> saved = ArgumentCaptor.forClass(ReportJob.class);
        verify(jobs).save(saved.capture());
        assertThat(saved.getValue().getKind()).isEqualTo(ReportJobKind.CLASS_DISTRIBUTION);
        assertThat(saved.getValue().getFormat()).isEqualTo(ReportJobFormat.CSV);
        assertThat(saved.getValue().getToDate()).isEqualTo(LocalDate.parse("2026-10-09"));
        assertThat(saved.getValue().getFromDate()).isEqualTo(LocalDate.parse("2026-09-09"));
        assertThat(saved.getValue().getGrouping()).isEqualTo("monthly");
        assertThat(item.id()).isEqualTo(7L);
        assertThat(item.status()).isEqualTo("QUEUED");
        assertThat(item.kind()).isEqualTo("class_distribution");
        verify(dispatcher).dispatch(7L);
    }

    @Test
    void aBusyWorkerPoolStillAcceptsTheJob() {
        saveAssignsId();
        when(dispatcher.dispatch(anyLong())).thenReturn(false);
        assertThat(service.submit(request("tdr", "json", "2026-09-01", "2026-09-30", "DAILY"), "u1").status())
                .isEqualTo("QUEUED");
    }

    @Test
    void unknownKindFormatAndReversedRangeAreRejected() {
        assertThatThrownBy(() -> service.submit(request("bookings", null, null, null, null), "u1"))
                .isInstanceOf(TrainException.class).hasMessageContaining("kind");
        assertThatThrownBy(() -> service.submit(request("tdr", "pdf", null, null, null), "u1"))
                .isInstanceOf(TrainException.class).hasMessageContaining("format");
        assertThatThrownBy(() -> service.submit(request("tdr", null, "2026-10-02", "2026-10-01", null), "u1"))
                .isInstanceOf(TrainException.class).hasMessageContaining("from_date");
        verify(jobs, never()).save(any());
    }

    @Test
    void tooManyActiveJobsAnswer429() {
        when(jobs.countActiveByRequestedBy("u1")).thenReturn(2L);
        assertThatThrownBy(() -> service.submit(request("tdr", null, null, null, null), "u1"))
                .isInstanceOfSatisfying(TrainException.class,
                        e -> assertThat(e.getStatus()).isEqualTo(HttpStatus.TOO_MANY_REQUESTS));
        verify(jobs, never()).save(any());
        verify(dispatcher, never()).dispatch(anyLong());
    }

    @Test
    void aJobOfSomeoneElseIsNotFound() {
        when(jobs.findById(5L)).thenReturn(Optional.of(job(5, "other", ReportJobStatus.COMPLETED)));
        assertThatThrownBy(() -> service.get(5, "u1")).isInstanceOfSatisfying(TrainException.class,
                e -> assertThat(e.getStatus()).isEqualTo(HttpStatus.NOT_FOUND));
        assertThatThrownBy(() -> service.download(5, "u1")).isInstanceOf(TrainException.class);
        assertThatThrownBy(() -> service.get(6, "u1")).isInstanceOf(TrainException.class);
    }

    @Test
    void downloadReturnsTheFileOfACompletedJob() {
        ReportJob done = job(5, "u1", ReportJobStatus.COMPLETED);
        done.setResultFileName("r.csv");
        done.setResultContentType("text/csv; charset=utf-8");
        done.setExpiresAt(OffsetDateTime.now(CLOCK).plusHours(1));
        when(jobs.findById(5L)).thenReturn(Optional.of(done));
        when(jobs.findResult(5L)).thenReturn(Optional.of(new byte[]{1, 2}));

        ReportJobDownload file = service.download(5, "u1");

        assertThat(file.fileName()).isEqualTo("r.csv");
        assertThat(file.content()).containsExactly(1, 2);
    }

    @Test
    void downloadStatesMapToConflictAndGone() {
        when(jobs.findById(1L)).thenReturn(Optional.of(job(1, "u1", ReportJobStatus.RUNNING)));
        ReportJob failed = job(2, "u1", ReportJobStatus.FAILED);
        failed.setFailureReason("boom");
        when(jobs.findById(2L)).thenReturn(Optional.of(failed));
        when(jobs.findById(3L)).thenReturn(Optional.of(job(3, "u1", ReportJobStatus.EXPIRED)));
        ReportJob late = job(4, "u1", ReportJobStatus.COMPLETED);
        late.setExpiresAt(OffsetDateTime.now(CLOCK).minusSeconds(1));
        when(jobs.findById(4L)).thenReturn(Optional.of(late));
        ReportJob lost = job(5, "u1", ReportJobStatus.COMPLETED);
        lost.setExpiresAt(OffsetDateTime.now(CLOCK).plusHours(1));
        when(jobs.findById(5L)).thenReturn(Optional.of(lost));
        when(jobs.findResult(5L)).thenReturn(Optional.empty());

        assertStatus(() -> service.download(1, "u1"), HttpStatus.CONFLICT);
        assertStatus(() -> service.download(2, "u1"), HttpStatus.CONFLICT);
        assertStatus(() -> service.download(3, "u1"), HttpStatus.GONE);
        assertStatus(() -> service.download(4, "u1"), HttpStatus.GONE);
        assertStatus(() -> service.download(5, "u1"), HttpStatus.GONE);
    }

    @Test
    void failureReasonIsShownOnlyForFailedJobsAndFileOnlyForCompleted() {
        ReportJob failed = job(2, "u1", ReportJobStatus.FAILED);
        failed.setFailureReason("boom");
        failed.setResultFileName("x.csv");
        when(jobs.findById(2L)).thenReturn(Optional.of(failed));
        ReportJobItem item = service.get(2, "u1");
        assertThat(item.failure_reason()).isEqualTo("boom");
        assertThat(item.file_name()).isNull();
    }

    private static void assertStatus(Runnable call, HttpStatus status) {
        assertThatThrownBy(call::run).isInstanceOfSatisfying(TrainException.class,
                e -> assertThat(e.getStatus()).isEqualTo(status));
    }
}
