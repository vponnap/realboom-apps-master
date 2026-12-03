package com.railcab.reports.generation.manual.queue.repository.jpa;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Repository;

import com.railcab.reports.constants.EnumHelper.MerchantSelectionType;
import com.railcab.reports.constants.EnumHelper.ProcessingStatus;
import com.railcab.reports.generation.manual.queue.MerchantReportBatch;
import com.railcab.reports.generation.manual.queue.persistence.jpa.MerchantReportBatchEntity;
import com.railcab.reports.generation.manual.queue.repository.MerchantReportBatchRepository;

/**
 * JPA adapter. {@link #claimNextQueuedAllBatch()} uses the same portable
 * fetch-candidates-then-conditional-update approach as
 * {@code MerchantReportJobJpaRepositoryAdapter#claimNextQueuedJob}.
 *
 * <p>{@link #updateBatchProgress} is a plain fetch-then-save rather than a CAS update: only the
 * single worker that exclusively claimed this batch via {@link #claimNextQueuedAllBatch()} ever
 * updates its progress fields, so there is no concurrent-writer race to guard against here.
 */
@Repository
@ConditionalOnProperty(prefix = "railcab.reports.persistence", name = "type", havingValue = "jpa")
public class MerchantReportBatchJpaRepositoryAdapter implements MerchantReportBatchRepository {

    private static final int CLAIM_CANDIDATE_BATCH_SIZE = 10;

    private final MerchantReportBatchJpaSpringRepository springRepository;

    public MerchantReportBatchJpaRepositoryAdapter(MerchantReportBatchJpaSpringRepository springRepository) {
        this.springRepository = springRepository;
    }

    @Override
    public MerchantReportBatch insert(MerchantReportBatch batch) {
        springRepository.save(toEntity(batch));
        return batch;
    }

    @Override
    public Optional<MerchantReportBatch> findById(String id) {
        return springRepository.findById(id).map(this::toDomain);
    }

    @Override
    public Optional<MerchantReportBatch> claimNextQueuedAllBatch() {
        List<MerchantReportBatchEntity> candidates = springRepository
                .findByStatusAndSelectionTypeOrderByCreatedAtAscIdAsc(ProcessingStatus.QUEUED,
                        MerchantSelectionType.ALL.name(), PageRequest.of(0, CLAIM_CANDIDATE_BATCH_SIZE));
        Instant now = Instant.now();
        for (MerchantReportBatchEntity candidate : candidates) {
            int updated = springRepository.claimById(candidate.getId(), now, ProcessingStatus.QUEUED,
                    ProcessingStatus.IN_PROGRESS);
            if (updated > 0) {
                return springRepository.findById(candidate.getId()).map(this::toDomain);
            }
        }
        return Optional.empty();
    }

    @Override
    public void updateBatchProgress(String batchId, String buildCursorMerchantId, Integer totalMerchants,
            Integer queuedMerchants, ProcessingStatus status, Instant buildCompletedAt, Instant expiresAt) {
        springRepository.findById(batchId).ifPresent(entity -> {
            if (buildCursorMerchantId != null) {
                entity.setBuildCursorMerchantId(buildCursorMerchantId);
            }
            if (totalMerchants != null) {
                entity.setTotalMerchants(totalMerchants);
            }
            if (queuedMerchants != null) {
                entity.setQueuedMerchants(queuedMerchants);
            }
            if (status != null) {
                entity.setStatus(status);
            }
            if (buildCompletedAt != null) {
                entity.setBuildCompletedAt(buildCompletedAt);
            }
            if (expiresAt != null) {
                entity.setExpiresAt(expiresAt);
            }
            springRepository.save(entity);
        });
    }

    @Override
    public boolean existsByIdAndStatus(String id, ProcessingStatus status) {
        return springRepository.existsByIdAndStatus(id, status);
    }

    @Override
    public void updateExpiresAtIfStatus(String batchId, ProcessingStatus status, Instant expiresAt) {
        springRepository.findById(batchId)
                .filter(entity -> entity.getStatus() == status)
                .ifPresent(entity -> {
                    entity.setExpiresAt(expiresAt);
                    springRepository.save(entity);
                });
    }

    @Override
    public long deleteByStatusAndBuildCompletedAtBefore(ProcessingStatus status, Instant cutoff) {
        return springRepository.deleteByStatusAndBuildCompletedAtBefore(status, cutoff);
    }

    private MerchantReportBatch toDomain(MerchantReportBatchEntity entity) {
        MerchantReportBatch batch = new MerchantReportBatch();
        batch.setId(entity.getId());
        batch.setProductName(entity.getProductName());
        batch.setReportName(entity.getReportName());
        batch.setReportCode(entity.getReportCode());
        batch.setUsername(entity.getUsername());
        batch.setSelectionType(entity.getSelectionType());
        batch.setRequest(entity.getRequest());
        batch.setReportSpec(entity.getReportSpec());
        batch.setStatus(entity.getStatus());
        batch.setCreatedAt(entity.getCreatedAt());
        batch.setBuildStartedAt(entity.getBuildStartedAt());
        batch.setBuildCompletedAt(entity.getBuildCompletedAt());
        batch.setExpiresAt(entity.getExpiresAt());
        batch.setBuildCursor(entity.getBuildCursor());
        batch.setBuildCursorMerchantId(entity.getBuildCursorMerchantId());
        batch.setUsingEmbeddedMerchantFallback(entity.getUsingEmbeddedMerchantFallback());
        batch.setTotalMerchants(entity.getTotalMerchants());
        batch.setQueuedMerchants(entity.getQueuedMerchants());
        batch.setFailureReason(entity.getFailureReason());
        return batch;
    }

    private MerchantReportBatchEntity toEntity(MerchantReportBatch batch) {
        return MerchantReportBatchEntity.builder()
                .id(batch.getId())
                .productName(batch.getProductName())
                .reportName(batch.getReportName())
                .reportCode(batch.getReportCode())
                .username(batch.getUsername())
                .selectionType(batch.getSelectionType())
                .request(batch.getRequest())
                .reportSpec(batch.getReportSpec())
                .status(batch.getStatus())
                .createdAt(batch.getCreatedAt())
                .buildStartedAt(batch.getBuildStartedAt())
                .buildCompletedAt(batch.getBuildCompletedAt())
                .expiresAt(batch.getExpiresAt())
                .buildCursor(batch.getBuildCursor())
                .buildCursorMerchantId(batch.getBuildCursorMerchantId())
                .usingEmbeddedMerchantFallback(batch.getUsingEmbeddedMerchantFallback())
                .totalMerchants(batch.getTotalMerchants())
                .queuedMerchants(batch.getQueuedMerchants())
                .failureReason(batch.getFailureReason())
                .build();
    }
}
