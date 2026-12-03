package com.railcab.reports.generation.manual.queue;

import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicBoolean;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.railcab.reports.constants.EnumHelper.ProcessingStatus;
import com.railcab.reports.generation.manual.queue.repository.MerchantReportBatchRepository;
import com.railcab.reports.setup.merchant.model.MerchantDirectoryEntry;
import com.railcab.reports.setup.merchant.repository.MerchantDirectoryRepository;

import com.railcab.reports.tenant.TenantSweeper;
import lombok.extern.slf4j.Slf4j;

@Component
@Slf4j
public class MerchantReportBatchBuilderWorker {

    private final MerchantReportBatchRepository batchRepository;
    private final MerchantDirectoryRepository merchantDirectoryRepository;
    private final MerchantReportJobService jobService;
    private final TenantSweeper tenantSweeper;
    private final AtomicBoolean polling = new AtomicBoolean(false);

    @Value("${report.merchant.batch-builder.enabled:true}")
    private boolean enabled;

    @Value("${report.merchant.enqueue-page-size:1000}")
    private int enqueuePageSize;

    @Value("${report.merchant.queue-cleanup.completed-retention-days:7}")
    private long completedRetentionDays;

    public MerchantReportBatchBuilderWorker(MerchantReportBatchRepository batchRepository,
                                            MerchantDirectoryRepository merchantDirectoryRepository,
                                            MerchantReportJobService jobService, TenantSweeper tenantSweeper) {
        this.tenantSweeper = tenantSweeper;
        this.batchRepository = batchRepository;
        this.merchantDirectoryRepository = merchantDirectoryRepository;
        this.jobService = jobService;
    }

    @Scheduled(fixedDelayString = "${report.merchant.batch-builder.fixed-delay-ms:2000}")
    public void buildNextBatchPage() {
        if (!enabled || !polling.compareAndSet(false, true)) {
            return;
        }
        try {
            // Batches of every organization are built, each with its own organization bound.
            tenantSweeper.forEachTenant(tenantId -> {
                MerchantReportBatch batch = claimNextBatch();
                if (batch != null) {
                    buildOnePage(batch);
                }
            });
        } catch (Exception ex) {
            log.error("Merchant report batch builder failed", ex);
        } finally {
            polling.set(false);
        }
    }

    private MerchantReportBatch claimNextBatch() {
        return batchRepository.claimNextQueuedAllBatch().orElse(null);
    }

    private void buildOnePage(MerchantReportBatch batch) {
        buildOneDirectoryPage(batch);
    }

    private void buildOneDirectoryPage(MerchantReportBatch batch) {
        int pageSize = Math.max(1, enqueuePageSize);
        List<MerchantDirectoryEntry> entries = merchantDirectoryRepository.findPageByProductNameAfterMid(
                batch.getProductName(), batch.getBuildCursorMerchantId(), pageSize);
        if (entries.isEmpty()) {
            completeBatch(batch);
            return;
        }

        List<String> merchantIds = entries.stream()
                .map(MerchantDirectoryEntry::getMid)
                .filter(Objects::nonNull)
                .distinct()
                .toList();
        int inserted = jobService.insertJobs(batch, merchantIds);
        String lastMid = entries.get(entries.size() - 1).getMid();
        int newTotalMerchants = batch.getTotalMerchants() + merchantIds.size();
        int newQueuedMerchants = batch.getQueuedMerchants() + inserted;

        ProcessingStatus newStatus;
        Instant buildCompletedAt = null;
        Instant expiresAt = null;
        if (entries.size() < pageSize) {
            newStatus = ProcessingStatus.SUCCESS;
            buildCompletedAt = Instant.now();
            if (newQueuedMerchants == 0) {
                expiresAt = computeExpiry(completedRetentionDays);
            }
        } else {
            newStatus = ProcessingStatus.QUEUED;
        }
        batchRepository.updateBatchProgress(batch.getId(), lastMid, newTotalMerchants, newQueuedMerchants, newStatus,
                buildCompletedAt, expiresAt);
    }

    private void completeBatch(MerchantReportBatch batch) {
        Instant expiresAt = batch.getQueuedMerchants() == 0 ? computeExpiry(completedRetentionDays) : null;
        batchRepository.updateBatchProgress(batch.getId(), null, null, null, ProcessingStatus.SUCCESS, Instant.now(),
                expiresAt);
    }

    private Instant computeExpiry(long retentionDays) {
        if (retentionDays <= 0) {
            return null;
        }
        return Instant.now().plusSeconds(retentionDays * 24 * 60 * 60);
    }
}
