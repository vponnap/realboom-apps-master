package com.railcab.train.reportjob;

import com.railcab.train.admin.report.AdminReportConstants;
import com.railcab.train.common.PageResult;
import com.railcab.train.common.TrainException;
import com.railcab.train.reportjob.dto.ReportJobDownload;
import com.railcab.train.reportjob.dto.ReportJobItem;
import com.railcab.train.reportjob.dto.SubmitReportJobRequest;
import com.railcab.train.reportjob.persistence.ReportJob;
import com.railcab.train.reportjob.repository.ReportJobRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.Locale;

/**
 * Implements {@link ReportJobUseCase}. Submitting only writes a QUEUED row and offers it to the bounded worker pool;
 * if every worker is busy the row waits and the maintenance sweep dispatches it later.
 */
@Service
public class ReportJobService implements ReportJobUseCase {

    private static final Logger log = LoggerFactory.getLogger(ReportJobService.class);

    private final ReportJobRepository jobs;
    private final ReportJobDispatcher dispatcher;
    private final ReportJobProperties properties;
    private final Clock clock;

    /**
     * @param jobs       job persistence
     * @param dispatcher worker hand-off
     * @param properties settings
     * @param clock      time source
     */
    public ReportJobService(ReportJobRepository jobs, ReportJobDispatcher dispatcher, ReportJobProperties properties,
                            Clock clock) {
        this.jobs = jobs;
        this.dispatcher = dispatcher;
        this.properties = properties;
        this.clock = clock;
    }

    @Override
    public ReportJobItem submit(SubmitReportJobRequest request, String userId) {
        ReportJobKind kind = ReportJobKind.parse(request.kind())
                .orElseThrow(() -> new TrainException("Unknown report kind: " + request.kind()));
        ReportJobFormat format = ReportJobFormat.parse(request.format())
                .orElseThrow(() -> new TrainException("Unknown report format: " + request.format()));
        LocalDate to = request.to_date() == null ? LocalDate.now(clock) : LocalDate.parse(request.to_date());
        LocalDate from = request.from_date() == null
                ? to.minusDays(AdminReportConstants.DEFAULT_RANGE_DAYS) : LocalDate.parse(request.from_date());
        if (from.isAfter(to)) {
            throw new TrainException("from_date must not be after to_date");
        }
        if (jobs.countActiveByRequestedBy(userId) >= properties.maxActivePerUser()) {
            throw new TrainException("Too many report jobs are already running; wait for one to finish",
                    HttpStatus.TOO_MANY_REQUESTS);
        }

        OffsetDateTime now = OffsetDateTime.now(clock);
        ReportJob job = new ReportJob();
        job.setKind(kind);
        job.setFormat(format);
        job.setFromDate(from);
        job.setToDate(to);
        job.setGrouping(request.grouping() == null
                ? ReportJobConstants.GROUPING_MONTHLY : request.grouping().toLowerCase(Locale.ROOT));
        job.setStatus(ReportJobStatus.QUEUED);
        job.setRequestedBy(userId);
        job.setCreatedAt(now);
        job.setUpdatedAt(now);
        ReportJob saved = jobs.save(job);

        boolean started = dispatcher.dispatch(saved.getId());
        log.info("train.report-job.submitted id={} kind={} format={} started={}", saved.getId(), kind, format, started);
        return ReportJobMapper.toItem(saved);
    }

    @Override
    public ReportJobItem get(long id, String userId) {
        return ReportJobMapper.toItem(owned(id, userId));
    }

    @Override
    public PageResult<ReportJobItem> list(String userId, int page, int pageSize) {
        PageResult<ReportJob> found = jobs.findByRequestedBy(userId, page - 1, pageSize);
        return new PageResult<>(found.content().stream().map(ReportJobMapper::toItem).toList(), found.totalElements(),
                found.totalPages(), found.size(), found.number(), found.numberOfElements(), found.first(), found.last(),
                found.empty());
    }

    @Override
    public ReportJobDownload download(long id, String userId) {
        ReportJob job = owned(id, userId);
        switch (job.getStatus()) {
            case QUEUED, RUNNING -> throw TrainException.conflict("The report is not ready yet");
            case FAILED -> throw TrainException.conflict("The report failed: " + job.getFailureReason());
            case EXPIRED -> throw gone();
            default -> { /* COMPLETED */ }
        }
        if (job.getExpiresAt() != null && job.getExpiresAt().isBefore(OffsetDateTime.now(clock))) {
            throw gone();
        }
        byte[] content = jobs.findResult(id).orElseThrow(ReportJobService::gone);
        return new ReportJobDownload(job.getResultFileName(), job.getResultContentType(), content);
    }

    private ReportJob owned(long id, String userId) {
        return jobs.findById(id).filter(job -> job.getRequestedBy().equals(userId))
                .orElseThrow(() -> TrainException.notFound("Report job not found"));
    }

    private static TrainException gone() {
        return new TrainException("The report has expired; request it again", HttpStatus.GONE);
    }
}
