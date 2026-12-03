package com.railcab.train.reportjob.repository.mongo;

import com.railcab.train.common.PageResult;
import com.railcab.train.persistence.mongo.MongoPersistenceTest;
import com.railcab.train.reportjob.ReportJobConstants;
import com.railcab.train.reportjob.ReportJobFormat;
import com.railcab.train.reportjob.ReportJobKind;
import com.railcab.train.reportjob.ReportJobStatus;
import com.railcab.train.reportjob.persistence.ReportJob;
import com.railcab.train.reportjob.repository.ReportJobRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Query;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@MongoPersistenceTest
class ReportJobMongoAdapterTest {

    private static final OffsetDateTime T0 = OffsetDateTime.parse("2026-10-09T10:00:00Z");

    @Autowired
    private ReportJobRepository jobs;
    @Autowired
    private MongoTemplate mongo;

    @BeforeEach
    void clean() {
        mongo.remove(new Query(), ReportJobConstants.JOB_COLLECTION);
        mongo.remove(new Query(), ReportJobConstants.RESULT_COLLECTION);
    }

    private ReportJob newJob(String user, ReportJobStatus status, OffsetDateTime at) {
        ReportJob job = new ReportJob();
        job.setKind(ReportJobKind.TDR);
        job.setFormat(ReportJobFormat.CSV);
        job.setFromDate(LocalDate.parse("2026-09-01"));
        job.setToDate(LocalDate.parse("2026-09-30"));
        job.setGrouping("monthly");
        job.setStatus(status);
        job.setRequestedBy(user);
        job.setCreatedAt(at);
        job.setUpdatedAt(at);
        return jobs.save(job);
    }

    @Test
    void saveAssignsIdAndVersionAndRoundTrips() {
        ReportJob saved = newJob("u1", ReportJobStatus.QUEUED, T0);
        assertThat(saved.getId()).isNotNull();
        assertThat(saved.getVersion()).isEqualTo(0L);
        ReportJob loaded = jobs.findById(saved.getId()).orElseThrow();
        assertThat(loaded.getKind()).isEqualTo(ReportJobKind.TDR);
        assertThat(loaded.getFromDate()).isEqualTo(LocalDate.parse("2026-09-01"));
        assertThat(loaded.getCreatedAt().toInstant()).isEqualTo(T0.toInstant());
    }

    @Test
    void aStaleWriteIsRejectedByOptimisticLocking() {
        ReportJob saved = newJob("u1", ReportJobStatus.QUEUED, T0);
        ReportJob first = jobs.findById(saved.getId()).orElseThrow();
        ReportJob second = jobs.findById(saved.getId()).orElseThrow();
        first.setStatus(ReportJobStatus.RUNNING);
        jobs.save(first);
        second.setStatus(ReportJobStatus.FAILED);
        assertThatThrownBy(() -> jobs.save(second)).isInstanceOf(OptimisticLockingFailureException.class);
    }

    @Test
    void claimSucceedsOnlyOnceAndOnlyForQueuedJobs() {
        ReportJob queued = newJob("u1", ReportJobStatus.QUEUED, T0);
        ReportJob done = newJob("u1", ReportJobStatus.COMPLETED, T0);

        assertThat(jobs.claim(queued.getId(), T0.plusSeconds(5))).isTrue();
        assertThat(jobs.claim(queued.getId(), T0.plusSeconds(6))).isFalse();
        assertThat(jobs.claim(done.getId(), T0)).isFalse();

        ReportJob claimed = jobs.findById(queued.getId()).orElseThrow();
        assertThat(claimed.getStatus()).isEqualTo(ReportJobStatus.RUNNING);
        assertThat(claimed.getStartedAt().toInstant()).isEqualTo(T0.plusSeconds(5).toInstant());
        assertThat(claimed.getVersion()).isEqualTo(1L);
        claimed.setStatus(ReportJobStatus.COMPLETED);
        assertThat(jobs.save(claimed).getVersion()).isEqualTo(2L);
    }

    @Test
    void listingIsPerUserNewestFirstAndCountsActiveJobs() {
        newJob("u1", ReportJobStatus.QUEUED, T0);
        ReportJob newest = newJob("u1", ReportJobStatus.RUNNING, T0.plusMinutes(1));
        newJob("u1", ReportJobStatus.COMPLETED, T0.plusMinutes(2));
        newJob("u2", ReportJobStatus.QUEUED, T0);

        PageResult<ReportJob> page = jobs.findByRequestedBy("u1", 0, 2);

        assertThat(page.totalElements()).isEqualTo(3);
        assertThat(page.content()).hasSize(2);
        assertThat(page.content().get(0).getStatus()).isEqualTo(ReportJobStatus.COMPLETED);
        assertThat(page.content().get(1).getId()).isEqualTo(newest.getId());
        assertThat(jobs.countActiveByRequestedBy("u1")).isEqualTo(2);
    }

    @Test
    void sweepQueriesFindOnlyTheDueJobs() {
        ReportJob oldQueued = newJob("u1", ReportJobStatus.QUEUED, T0);
        newJob("u1", ReportJobStatus.QUEUED, T0.plusHours(1));
        ReportJob finished = newJob("u1", ReportJobStatus.COMPLETED, T0);
        finished.setExpiresAt(T0.plusHours(2));
        jobs.save(finished);
        ReportJob notDue = newJob("u1", ReportJobStatus.COMPLETED, T0);
        notDue.setExpiresAt(T0.plusHours(5));
        jobs.save(notDue);

        List<ReportJob> queued = jobs.findByStatusUpdatedBefore(ReportJobStatus.QUEUED, T0.plusMinutes(30), 10);
        List<ReportJob> due = jobs.findDueForExpiry(T0.plusHours(3), 10);

        assertThat(queued).extracting(ReportJob::getId).containsExactly(oldQueued.getId());
        assertThat(due).extracting(ReportJob::getId).containsExactly(finished.getId());
    }

    @Test
    void resultsAreStoredReplacedAndDeletedAlongWithTheJob() {
        ReportJob job = newJob("u1", ReportJobStatus.COMPLETED, T0);
        byte[] big = new byte[5000];
        big[4999] = 9;

        jobs.saveResult(job.getId(), big);
        assertThat(jobs.findResult(job.getId())).hasValueSatisfying(bytes -> assertThat(bytes).isEqualTo(big));
        jobs.saveResult(job.getId(), new byte[]{1});
        assertThat(jobs.findResult(job.getId())).hasValueSatisfying(bytes -> assertThat(bytes).containsExactly(1));

        jobs.deleteResult(job.getId());
        jobs.deleteResult(job.getId());
        assertThat(jobs.findResult(job.getId())).isEmpty();

        jobs.saveResult(job.getId(), new byte[]{2});
        jobs.deleteById(job.getId());
        jobs.deleteById(job.getId());
        assertThat(jobs.findById(job.getId())).isEmpty();
        assertThat(jobs.findResult(job.getId())).isEmpty();
    }
}
