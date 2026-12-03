package com.railcab.reports.generation.scheduled;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.railcab.reports.constants.EnumHelper.ProcessingStatus;
import com.railcab.reports.constants.EnumHelper.FileStatusEnum;
import com.railcab.reports.constants.EnumHelper.ReportFrequencyEnum;
import com.railcab.reports.constants.EnumHelper.ReportFormatEnum;
import com.railcab.reports.constants.EnumHelper.StorageCategoryEnum;
import com.railcab.reports.constants.ReportsConstants;
import com.railcab.reports.generation.metadata.repository.ReportsMetadataRepository;
import com.railcab.reports.domain.events.ReportDomainEventPublisher;
import com.railcab.reports.domain.events.ReportJobLifecycleEventType;
import com.railcab.reports.execution.pipeline.ReportExecutionPipeline;
import com.railcab.reports.generation.metadata.ReportsMetadataStateMachine;
import com.railcab.reports.generation.metadata.model.ReportsMetadata;
import com.railcab.reports.setup.systemconfig.model.SystemConfiguration;
import com.railcab.reports.setup.reportsconfig.model.ReportSpec;
import com.railcab.reports.setup.reportsconfig.model.SearchFilterRequest;
import com.railcab.reports.generation.config.ReportConfigService;
import com.railcab.reports.generation.delivery.ReportDeliveryService;
import com.railcab.reports.exceptions.ResourceNotFoundException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Service
@Slf4j
public class ScheduledReportExecutionService implements com.railcab.reports.generation.scheduled.ScheduledReportExecutionUseCaseService {

    private final ReportsMetadataRepository reportsMetadataRepository;
    private final ReportExecutionPipeline pipeline;
    private final ReportConfigService configService;
    private final ReportDeliveryService deliveryService;
    private final ReportDomainEventPublisher domainEventPublisher;
    private final ObjectMapper objectMapper;

    public ScheduledReportExecutionService(ReportsMetadataRepository reportsMetadataRepository,
                                           ReportExecutionPipeline pipeline,
                                           ReportConfigService configService,
                                           ReportDeliveryService deliveryService,
                                           ReportDomainEventPublisher domainEventPublisher,
                                           ObjectMapper objectMapper) {
        this.reportsMetadataRepository = reportsMetadataRepository;
        this.pipeline = pipeline;
        this.configService = configService;
        this.deliveryService = deliveryService;
        this.domainEventPublisher = domainEventPublisher;
        this.objectMapper = objectMapper;
    }

    public void executeJob(String metadataId) {
        log.info(ReportsConstants.LOG_REPORT_JOB_TRIGGERED, metadataId);
        ReportsMetadata metadata = reportsMetadataRepository.findById(metadataId).orElse(null);
        if (metadata == null) {
            log.error(ReportsConstants.LOG_REPORT_JOB_METADATA_NOT_FOUND, metadataId);
            return;
        }
        String productName = metadata.getProductName();
        String reportCode = metadata.getReportCode();
        Integer reportVersion = metadata.getReportVersion();
        log.info(ReportsConstants.LOG_REPORT_JOB_METADATA_LOADED, metadataId, productName, reportCode, reportVersion);

        Instant start = Instant.now();
        ReportSpec spec = null;

        try {
            log.info(ReportsConstants.LOG_REPORT_JOB_MARK_IN_PROGRESS, metadataId);
            ReportsMetadataStateMachine.markInProgress(metadata);
            metadata.setExecutionStartTime(start);
            reportsMetadataRepository.update(metadata);
            domainEventPublisher.publishJobLifecycle(ReportJobLifecycleEventType.JOB_STARTED, metadata,
                    metadata.getTriggeredBy(), null);

            spec = configService.loadSpec(reportCode, reportVersion, productName);
            if (spec == null) {
                throw new ResourceNotFoundException(ReportsConstants.REPORT_SPEC_NOT_FOUND_MSG);
            }
            applyExecutionContext(spec, metadata);

            log.info(ReportsConstants.LOG_REPORT_JOB_PIPELINE_START, metadataId, productName, reportCode);
            SystemConfiguration systemConfig = configService.fetchSystemConfig(productName);
            deliveryService.sendEmailGeneric(productName, spec.getOutputFileName(), null, null, false, spec, systemConfig);
            reportsMetadataRepository.update(metadata);

            pipeline.executeReport(configService.loadConfig(productName), spec, productName, LocalDateTime.now(), true, metadata);

            if (metadata.getProcessingStatus() == ProcessingStatus.SUCCESS
                    || metadata.getProcessingStatus() == ProcessingStatus.GENERATED) {
                domainEventPublisher.publishJobLifecycle(ReportJobLifecycleEventType.JOB_COMPLETED, metadata,
                        metadata.getTriggeredBy(), null);
            } else if (metadata.getProcessingStatus() == ProcessingStatus.CANCELLED) {
                domainEventPublisher.publishJobLifecycle(ReportJobLifecycleEventType.JOB_CANCELLED, metadata,
                        metadata.getTriggeredBy(), null);
            } else if (metadata.getProcessingStatus() == ProcessingStatus.FAILED) {
                domainEventPublisher.publishJobLifecycle(ReportJobLifecycleEventType.JOB_FAILED, metadata,
                        metadata.getTriggeredBy(), metadata.getFailureReason());
            }
            log.info(ReportsConstants.LOG_REPORT_JOB_PIPELINE_SUCCESS, metadataId);
        } catch (Exception e) {
            FileStatusEnum fileStatus = metadata.getFileStatus() != null ? metadata.getFileStatus() : FileStatusEnum.FAILED;
            ReportsMetadataStateMachine.markFailed(metadata, fileStatus, e.getMessage(),
                    metadata.getFailureCode());
            domainEventPublisher.publishJobLifecycle(ReportJobLifecycleEventType.JOB_FAILED, metadata,
                    metadata.getTriggeredBy(), e.getMessage());
            log.error(ReportsConstants.LOG_REPORT_JOB_EXECUTION_FAILED, metadataId, e.getMessage(), e);
        } finally {
            Instant end = Instant.now();
            long durationMs = Duration.between(start, end).toMillis();
            metadata.setExecutionEndTime(end);
            metadata.setTotalExecutionDurationMs(durationMs);
            reportsMetadataRepository.update(metadata);
            log.info(ReportsConstants.LOG_REPORT_JOB_FINISHED, metadataId, metadata.getProcessingStatus(), durationMs);
        }
    }

    private void applyExecutionContext(ReportSpec spec, ReportsMetadata metadata) {
        Map<String, Object> context = metadata.getExecutionContext();
        if (context == null) {
            return;
        }
        if (context.containsKey("reportFrequency")) {
            ReportFrequencyEnum frequency = objectMapper.convertValue(context.get("reportFrequency"),
                    ReportFrequencyEnum.class);
            spec.setReportFrequency(frequency);
        }
        if (context.containsKey("reportFormat")) {
            spec.setReportFormat(objectMapper.convertValue(context.get("reportFormat"), ReportFormatEnum.class));
        }
        if (context.containsKey("reportFormats")) {
            spec.setReportFormats(objectMapper.convertValue(context.get("reportFormats"),
                    new TypeReference<List<ReportFormatEnum>>() {
                    }));
        }
        if (context.containsKey("fileStorageChannel")) {
            spec.setFileStorageChannel(objectMapper.convertValue(context.get("fileStorageChannel"),
                    StorageCategoryEnum.class));
        }
        if (context.containsKey("emailSubject")) {
            spec.setEmailSubject(objectMapper.convertValue(context.get("emailSubject"), String.class));
        }
        if (context.containsKey("emailRecipients")) {
            spec.setEmailRecipients(objectMapper.convertValue(context.get("emailRecipients"),
                    new TypeReference<List<String>>() {
                    }));
        }
        if (context.containsKey("emailCcRecipients")) {
            spec.setEmailCcRecipients(objectMapper.convertValue(context.get("emailCcRecipients"),
                    new TypeReference<List<String>>() {
                    }));
        }
        if (context.containsKey("filtersRequired")) {
            spec.setFiltersRequired(objectMapper.convertValue(context.get("filtersRequired"), Boolean.class));
        }
        if (context.containsKey("scheduledFromDate") && context.containsKey("scheduledToDate")) {
            ReportSpec runtimeSpec = spec;
            LocalDate scheduledFromDate = objectMapper.convertValue(context.get("scheduledFromDate"), LocalDate.class);
            LocalDate scheduledToDate = objectMapper.convertValue(context.get("scheduledToDate"), LocalDate.class);
            List<com.railcab.reports.setup.reportsconfig.model.ReportScheduleConfig> schedules =
                    runtimeSpec.getSchedules() == null ? new ArrayList<>() : new ArrayList<>(runtimeSpec.getSchedules());
            com.railcab.reports.setup.reportsconfig.model.ReportScheduleConfig schedule = schedules.stream()
                    .filter(com.railcab.reports.setup.reportsconfig.model.ReportScheduleConfig::isActiveSchedule)
                    .findFirst()
                    .orElseGet(() -> {
                        com.railcab.reports.setup.reportsconfig.model.ReportScheduleConfig created =
                                new com.railcab.reports.setup.reportsconfig.model.ReportScheduleConfig();
                        schedules.add(created);
                        return created;
                    });
            schedule.setScheduledFromDate(scheduledFromDate);
            schedule.setScheduledToDate(scheduledToDate);
            runtimeSpec.setSchedules(schedules);
        }
        if (context.containsKey("manualFromDate") && context.containsKey("manualToDate")) {
            spec.setManualFromDate(objectMapper.convertValue(context.get("manualFromDate"), LocalDate.class));
            spec.setManualToDate(objectMapper.convertValue(context.get("manualToDate"), LocalDate.class));
        }
        if (context.containsKey("customFromDate") && context.containsKey("customToDate")) {
            spec.setCustomFromDate(objectMapper.convertValue(context.get("customFromDate"), LocalDate.class));
            spec.setCustomToDate(objectMapper.convertValue(context.get("customToDate"), LocalDate.class));
        }
        if (!context.containsKey(ReportsConstants.CONTEXT_FILTERS)) {
            return;
        }
        List<SearchFilterRequest> filters = objectMapper.convertValue(context.get(ReportsConstants.CONTEXT_FILTERS),
                new TypeReference<List<SearchFilterRequest>>() {
                });
        spec.setFilters(filters);
    }
}
