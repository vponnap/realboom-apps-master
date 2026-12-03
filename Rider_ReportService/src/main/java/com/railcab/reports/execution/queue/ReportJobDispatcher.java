package com.railcab.reports.execution.queue;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;

import com.railcab.reports.generation.orchestration.ReportGenerationOrchestrator;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Service;

import lombok.extern.slf4j.Slf4j;

@Service
@Slf4j
public class ReportJobDispatcher {

    private final Executor reportSchedulerExecutor;
    private final ReportGenerationOrchestrator reportGenerationService;

    public ReportJobDispatcher(@Qualifier("reportSchedulerExecutor") Executor executor, @Lazy ReportGenerationOrchestrator reportGenerationService) {
        this.reportSchedulerExecutor = executor;
        this.reportGenerationService = reportGenerationService;
    }

    public void dispatch(String metadataId) {
        CompletableFuture.runAsync(() -> reportGenerationService.executeJob(metadataId), reportSchedulerExecutor)
                .exceptionally(ex -> {
                    log.error("Async report job dispatch failed | metadataId={}", metadataId, ex);
                    return null;
                });
    }
}
