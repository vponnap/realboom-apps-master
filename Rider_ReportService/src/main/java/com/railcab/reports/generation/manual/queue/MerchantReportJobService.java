package com.railcab.reports.generation.manual.queue;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import com.railcab.reports.constants.EnumHelper.MerchantSelectionType;
import com.railcab.reports.constants.EnumHelper.ProcessingStatus;
import com.railcab.reports.dto.CommonRequestObject;
import com.railcab.reports.generation.manual.queue.repository.MerchantReportBatchRepository;
import com.railcab.reports.generation.manual.queue.repository.MerchantReportJobRepository;
import com.railcab.reports.setup.reportsconfig.model.ReportSpec;

@Service
public class MerchantReportJobService {

    private final MerchantReportBatchRepository batchRepository;
    private final MerchantReportJobRepository jobRepository;

    @Value("${report.merchant.queue-cleanup.completed-retention-days:7}")
    private long completedRetentionDays;

    public MerchantReportJobService(MerchantReportBatchRepository batchRepository,
                                    MerchantReportJobRepository jobRepository) {
        this.batchRepository = batchRepository;
        this.jobRepository = jobRepository;
    }

    public MerchantReportQueueResult enqueueSelectedMerchants(CommonRequestObject request, ReportSpec spec,
                                                              List<String> merchantIds, String username) {
        MerchantReportBatch batch = createBatch(request, spec, username, MerchantSelectionType.SPECIFIC.name(),
                ProcessingStatus.IN_PROGRESS);
        int queued = insertJobs(batch, merchantIds);
        markBatchBuilt(batch.getId(), queued, queued);
        return new MerchantReportQueueResult(batch.getId(), merchantIds.size(), queued, ProcessingStatus.SUCCESS.name());
    }

    public MerchantReportQueueResult enqueueAllMerchants(CommonRequestObject request, ReportSpec spec, String username) {
        MerchantReportBatch batch = createBatch(request, spec, username, MerchantSelectionType.ALL.name(),
                ProcessingStatus.QUEUED);
        return new MerchantReportQueueResult(batch.getId(), 0, 0, ProcessingStatus.QUEUED.name());
    }

    int insertJobs(MerchantReportBatch batch, List<String> merchantIds) {
        if (merchantIds == null || merchantIds.isEmpty()) {
            return 0;
        }
        Instant now = Instant.now();
        List<MerchantReportJob> jobs = new ArrayList<>(merchantIds.size());
        for (String merchantId : merchantIds) {
            MerchantReportJob job = new MerchantReportJob();
            job.setBatchId(batch.getId());
            job.setProductName(batch.getProductName());
            job.setReportName(batch.getReportName());
            job.setReportCode(batch.getReportCode());
            job.setMerchantId(merchantId);
            job.setStatus(ProcessingStatus.QUEUED);
            job.setQueuedAt(now);
            job.setAttemptCount(0);
            jobs.add(job);
        }
        jobRepository.insertAll(jobs);
        return jobs.size();
    }

    private MerchantReportBatch createBatch(CommonRequestObject request, ReportSpec spec, String username,
                                            String selectionType, ProcessingStatus status) {
        MerchantReportBatch batch = new MerchantReportBatch();
        batch.setId(UUID.randomUUID().toString());
        batch.setProductName(request.getProductName());
        batch.setReportName(spec.getOutputFileName());
        batch.setReportCode(spec.getReportCode());
        batch.setUsername(username);
        batch.setSelectionType(selectionType);
        batch.setRequest(request);
        batch.setReportSpec(spec);
        batch.setStatus(status);
        batch.setCreatedAt(Instant.now());
        batch.setBuildCursor(0);
        batch.setTotalMerchants(0);
        batch.setQueuedMerchants(0);
        return batchRepository.insert(batch);
    }

    private void markBatchBuilt(String batchId, int total, int queued) {
        Instant expiresAt = queued == 0 ? computeExpiry(completedRetentionDays) : null;
        batchRepository.updateBatchProgress(batchId, null, total, queued, ProcessingStatus.SUCCESS, Instant.now(),
                expiresAt);
    }

    private Instant computeExpiry(long retentionDays) {
        if (retentionDays <= 0) {
            return null;
        }
        return Instant.now().plusSeconds(retentionDays * 24 * 60 * 60);
    }
}
