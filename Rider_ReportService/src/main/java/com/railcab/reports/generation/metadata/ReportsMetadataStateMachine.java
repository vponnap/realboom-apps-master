package com.railcab.reports.generation.metadata;

import com.railcab.reports.constants.EnumHelper.DeliveryStatus;
import com.railcab.reports.constants.EnumHelper.FileStatusEnum;
import com.railcab.reports.constants.EnumHelper.ProcessingStatus;
import com.railcab.reports.generation.metadata.model.ReportsMetadata;
import lombok.extern.slf4j.Slf4j;

import java.time.Instant;
import java.util.EnumSet;
import java.util.Set;

/**
 * Centralized transitions for report metadata lifecycle fields.
 */
@Slf4j
public final class ReportsMetadataStateMachine {

    private static final Set<ProcessingStatus> TERMINAL_STATUSES =
            EnumSet.of(ProcessingStatus.SUCCESS, ProcessingStatus.FAILED, ProcessingStatus.CANCELLED);

    private ReportsMetadataStateMachine() {
    }

    public static void markQueued(ReportsMetadata metadata) {
        transition(metadata, ProcessingStatus.QUEUED);
        metadata.setFileStatus(FileStatusEnum.NOT_STARTED);
        metadata.setQueuedAt(Instant.now());
    }

    public static void markInProgress(ReportsMetadata metadata) {
        transition(metadata, ProcessingStatus.IN_PROGRESS);
        metadata.setFileStatus(FileStatusEnum.IN_PROGRESS);
    }

    public static void markGenerated(ReportsMetadata metadata) {
        transition(metadata, ProcessingStatus.GENERATED);
        metadata.setFileStatus(FileStatusEnum.GENERATED);
    }

    public static void markSuccess(ReportsMetadata metadata) {
        transition(metadata, ProcessingStatus.SUCCESS);
        metadata.setDeliveryStatus(DeliveryStatus.SENT);
    }

    public static void markCancelled(ReportsMetadata metadata, String reason, String code) {
        transition(metadata, ProcessingStatus.CANCELLED);
        if (metadata.getFileStatus() != null && metadata.getFileStatus() != FileStatusEnum.NOT_STARTED) {
            metadata.setFileStatus(FileStatusEnum.FAILED);
        } else {
            metadata.setFileStatus(FileStatusEnum.NOT_STARTED);
        }
        metadata.setFailureReason(reason);
        metadata.setFailureCode(code);
    }

    public static void markFailed(ReportsMetadata metadata, FileStatusEnum fileStatus, String reason, String code) {
        transition(metadata, ProcessingStatus.FAILED);
        if (fileStatus == null || fileStatus == FileStatusEnum.IN_PROGRESS) {
            metadata.setFileStatus(FileStatusEnum.FAILED);
        } else {
            metadata.setFileStatus(fileStatus);
        }
        metadata.setFailureReason(reason);
        metadata.setFailureCode(code);
    }

    public static void markDeliveryInProgress(ReportsMetadata metadata) {
        metadata.setDeliveryStatus(DeliveryStatus.IN_PROGRESS);
    }

    public static void markDeliveryFailed(ReportsMetadata metadata) {
        metadata.setDeliveryStatus(DeliveryStatus.FAILED);
    }

    public static void markCancellationRequested(ReportsMetadata metadata) {
        metadata.setCancellationRequested(true);
        metadata.setCancellationRequestedAt(Instant.now());
        transition(metadata, ProcessingStatus.CANCELLED);
    }

    public static void clearFailure(ReportsMetadata metadata) {
        metadata.setFailureReason(null);
        metadata.setFailureCode(null);
    }

    private static void transition(ReportsMetadata metadata, ProcessingStatus target) {
        ProcessingStatus current = metadata.getProcessingStatus();
        if (current != null && current != target && TERMINAL_STATUSES.contains(current)) {
            log.warn("Metadata transition from terminal status {} to {}", current, target);
        }
        metadata.setProcessingStatus(target);
    }
}
