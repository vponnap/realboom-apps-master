package com.railcab.reports.generation.metadata;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.railcab.reports.constants.EnumHelper.DeliveryStatus;
import com.railcab.reports.constants.EnumHelper.FileStatusEnum;
import com.railcab.reports.constants.EnumHelper.ReportFrequencyEnum;
import com.railcab.reports.constants.EnumHelper.ReportSchedulerName;
import com.railcab.reports.constants.EnumHelper.RetryStatus;
import com.railcab.reports.constants.ReportsConstants;
import com.railcab.reports.generation.metadata.repository.ReportsMetadataRepository;
import com.railcab.reports.execution.tracking.ReportExecutionTracker;
import com.railcab.reports.generation.metadata.ReportsMetadataStateMachine;
import com.railcab.reports.setup.reportsconfig.model.ReportsConfiguration;
import com.railcab.reports.setup.reportsconfig.repository.ReportsConfigurationRepository;
import com.railcab.reports.generation.metadata.model.ReportsMetadata;
import com.railcab.reports.setup.reportsconfig.model.ReportSpec;
import com.railcab.reports.generation.metadata.ReportMetadataService;

import lombok.extern.slf4j.Slf4j;

/**
 * Persists metadata, execution stats, and lifecycle updates for reports.
 */
@Service
@Slf4j
@Transactional(readOnly = true)
public class ReportMetadataServiceImpl implements ReportMetadataService {

	private final ReportsMetadataRepository reportsMetadataRepository;
	private final ReportsConfigurationRepository reportsConfigurationRepository;

	public ReportMetadataServiceImpl(ReportsMetadataRepository reportsMetadataRepository,
			ReportsConfigurationRepository reportsConfigurationRepository) {
		this.reportsMetadataRepository = reportsMetadataRepository;
		this.reportsConfigurationRepository = reportsConfigurationRepository;
	}

	/**
	 * Creates and persists the initial metadata record.
	 */
	@Override
	@Transactional
	public ReportsMetadata createMetadataRecord(ReportSpec spec, String productName, String fileName,
			String triggeredBy, String merchantId) {
//		log.info(ReportsConstants.LOG_METADATA_CREATE, productName, fileName, spec.getReportFormat(),
//				spec.getDeliveryChannel());
		ReportsMetadata metadata = new ReportsMetadata();
		try {
			metadata.setProductName(productName);
			metadata.setFileName(fileName);
			metadata.setReportFormat(spec.getReportFormat());
			metadata.setFileGeneratedDate(LocalDate.now().toString());
			metadata.setFileStorageChannel(spec.getFileStorageChannel());
			metadata.setDeliveryChannel("NMS");
			ReportsMetadataStateMachine.markGenerated(metadata);
			metadata.setFileGeneratedTime(LocalTime.now().format(DateTimeFormatter.ofPattern(ReportsConstants.HHMMSS)));
			ReportsMetadataStateMachine.markDeliveryInProgress(metadata);
			metadata.setExecutionStartTime(Instant.now());
			metadata.setReportCode(spec.getReportCode());
			metadata.setReportVersion(spec.getVersion());
			metadata.setTriggeredBy(triggeredBy);
			metadata.setMerchantId(merchantId);
			metadata.setVisibleToAll(spec.getVisibleToAll());
			metadata.setAllowedDepartments(spec.getAllowedDepartments());
			metadata.setAllowedUserGroups(spec.getAllowedUserGroups());
			metadata.setAllowedUsers(spec.getAllowedUsers());
			metadata.setAllowedRoles(spec.getAllowedRoles());
			metadata.setReportFrequency(spec.getReportFrequency());
			metadata.setConfiguredReportFrequency(spec.getReportFrequency());
			metadata.setDataPeriodFrequency(resolveDataPeriodFrequency(spec));
			if (ReportsConstants.EXECUTION_TYPE_SCHEDULER.equals(triggeredBy)) {
				metadata.setSchedulerFrequency(spec.getReportFrequency());
				metadata.setSchedulerName(resolveSchedulerName(spec.getReportFrequency()));
			} else if (isCustomExecution(spec)) {
				metadata.setCustomFrequency(spec.getReportFrequency());
			} else {
				metadata.setManualFrequency(spec.getReportFrequency());
			}
			metadata.setExecutionType("REPORT_RUN");
                        metadata.setTriggeredByUser(null);
			metadata.setTemplateCode(spec.getTemplateCode());
			metadata.setTemplateVersion(spec.getTemplateVersion());
			Map<String, Object> context = new HashMap<>();
			context.put(ReportsConstants.CONTEXT_REPORT_CODE, spec.getReportCode());
			if (spec.getVersion() != null) {
				context.put(ReportsConstants.CONTEXT_REPORT_VERSION, spec.getVersion());
			}
			if (spec.getReportFrequency() != null) {
				context.put("reportFrequency", spec.getReportFrequency());
				context.put("configuredReportFrequency", spec.getReportFrequency());
			}
			ReportFrequencyEnum dataPeriodFrequency = resolveDataPeriodFrequency(spec);
			if (dataPeriodFrequency != null) {
				context.put("dataPeriodFrequency", dataPeriodFrequency);
			}
			if (ReportsConstants.EXECUTION_TYPE_SCHEDULER.equals(triggeredBy) && spec.getReportFrequency() != null) {
				context.put("schedulerFrequency", spec.getReportFrequency());
			} else if (isCustomExecution(spec) && spec.getReportFrequency() != null) {
				context.put("customFrequency", spec.getReportFrequency());
			} else if (spec.getReportFrequency() != null) {
				context.put("manualFrequency", spec.getReportFrequency());
			}
			if (spec.getFilters() != null) {
				context.put(ReportsConstants.CONTEXT_FILTERS, spec.getFilters());
			}
			if (spec.hasScheduledDateRange()) {
				context.put("scheduledFromDate", spec.getExecutionFromDate());
				context.put("scheduledToDate", spec.getExecutionToDate());
			}
			if (spec.hasManualDateRange()) {
				context.put("manualFromDate", spec.getManualFromDate());
				context.put("manualToDate", spec.getManualToDate());
			}
			if (spec.hasCustomDateRange()) {
				context.put("customFromDate", spec.getCustomFromDate());
				context.put("customToDate", spec.getCustomToDate());
			}
			metadata.setExecutionContext(context);
			metadata.setAttemptCount(1);
			metadata.setMaxRetries(3);
			metadata.setRetryable(false);
			metadata.setRetryStatus(RetryStatus.NOT_ELIGIBLE);
			reportsMetadataRepository.save(metadata);
			log.debug(ReportsConstants.LOG_METADATA_CREATED_PRE_PERSIST, metadata);
			return metadata;
		} catch (Exception e) {
			log.error(ReportsConstants.LOG_METADATA_CREATE_FAILED, fileName, productName, e.getMessage(), e);
			throw e;
		}
	}

	private ReportFrequencyEnum resolveDataPeriodFrequency(ReportSpec spec) {
		if (spec == null || spec.getReportFrequency() == null) {
			return null;
		}
		if (Boolean.TRUE.equals(spec.getFetchEntireCollection())) {
			return null;
		}
		if (spec.isFiltersRequired() && spec.getFilters() != null && !spec.getFilters().isEmpty()) {
			return null;
		}
		if (spec.hasExecutionDateRange()) {
			return null;
		}
		return spec.getReportFrequency();
	}

	private boolean isCustomExecution(ReportSpec spec) {
		return spec != null && ((spec.getFilters() != null && !spec.getFilters().isEmpty())
				|| spec.hasCustomDateRange());
	}

	public static String resolveSchedulerName(ReportFrequencyEnum frequency) {
		return switch (frequency) {
		case DAILY -> ReportSchedulerName.DAILY_REPORT_CRON.name();
		case WEEKLY -> ReportSchedulerName.WEEKLY_REPORT_CRON.name();
		case MONTHLY -> ReportSchedulerName.MONTHLY_REPORT_CRON.name();
		case CUSTOM -> null;
		};
	}

	/**
	 * Persists execution steps and timing information.
	 */
	@Override
	@Transactional
	public void persistExecution(ReportsMetadata metadata, ReportExecutionTracker tracker, Instant pipelineStart) {
		if (metadata.getExecutionStartTime() == null) {
			metadata.setExecutionStartTime(pipelineStart);
		}
		metadata.setExecutionSteps(tracker.getSteps());
		Instant executionEnd = Instant.now();
		metadata.setExecutionEndTime(executionEnd);
		metadata.setTotalExecutionDurationMs(Duration.between(metadata.getExecutionStartTime(), executionEnd).toMillis());
		reportsMetadataRepository.update(metadata);
	}

	/**
	 * Marks execution failed and updates config stats.
	 */
	@Override
	@Transactional
	public void failAndReturn(ReportsMetadata metadata, ReportSpec spec, String productName, String reason) {
		log.warn(ReportsConstants.LOG_EXECUTION_FAILING, spec.getOutputFileName(), reason);
		try {
			ReportsMetadataStateMachine.markFailed(metadata, FileStatusEnum.FAILED, reason, metadata.getFailureCode());
			ReportsMetadataStateMachine.markDeliveryFailed(metadata);
			metadata.setRetryable(false);
			metadata.setRetryStatus(RetryStatus.NOT_ELIGIBLE);
			reportsMetadataRepository.update(metadata);
			markExecutionFailure(spec);
			saveUpdatedSpecToConfiguration(spec, productName);
		} catch (Exception e) {
			log.error(ReportsConstants.LOG_EXECUTION_FAIL_UPDATE_ERROR, spec.getOutputFileName(), e);
		}
	}

	/**
	 * Updates success counters on the schedule.
	 */
	@Override
	@Transactional
	public ReportSpec markExecutionSuccess(ReportSpec schedule) {
		log.info(ReportsConstants.LOG_EXECUTION_SUCCESS_MARK, schedule.getCronScheduleType(), schedule.getTotalRuns(),
				schedule.getSuccessCount());
		try {
			long oldRuns = schedule.getTotalRuns();
			long oldSuccess = schedule.getSuccessCount();
			schedule.setTotalRuns(oldRuns + 1);
			schedule.setSuccessCount(oldSuccess + 1);
			double rate = ((double) schedule.getSuccessCount() / schedule.getTotalRuns()) * 100.0;
			schedule.setSuccessRate(rate);
			Instant now = Instant.now();
			schedule.setLastExecutedAt(now);
			log.info(ReportsConstants.LOG_EXECUTION_SUCCESS_RECORDED, schedule.getCronScheduleType(),
					schedule.getTotalRuns(), schedule.getSuccessCount(), rate, now);
			return schedule;
		} catch (Exception e) {
			log.info(ReportsConstants.LOG_EXECUTION_SUCCESS_UPDATE_ERROR, schedule.getCronScheduleType(),
					e.getMessage(), e);
			throw e;
		}
	}

	/**
	 * Updates failure counters on the schedule.
	 */
	@Override
	@Transactional
	public ReportSpec markExecutionFailure(ReportSpec schedule) {
		log.info(ReportsConstants.LOG_EXECUTION_FAILURE_MARK, schedule.getCronScheduleType(), schedule.getTotalRuns(),
				schedule.getSuccessCount());
		try {
			long oldRuns = schedule.getTotalRuns();
			long oldSuccess = schedule.getSuccessCount();
			schedule.setTotalRuns(oldRuns + 1);
			double rate = ((double) oldSuccess / schedule.getTotalRuns()) * 100.0;
			schedule.setSuccessRate(rate);
			log.info(ReportsConstants.LOG_EXECUTION_FAILURE_RECORDED, schedule.getCronScheduleType(),
					schedule.getTotalRuns(), schedule.getSuccessCount(), rate);
			return schedule;
		} catch (Exception e) {
			log.info(ReportsConstants.LOG_EXECUTION_FAILURE_UPDATE_ERROR, schedule.getCronScheduleType(),
					e.getMessage(), e);
			throw e;
		}
	}

	/**
	 * Writes updated spec stats back to configuration.
	 */
	@Override
	@Transactional
	public void saveUpdatedSpecToConfiguration(ReportSpec updatedSpec, String productName) {
		log.info(ReportsConstants.LOG_EXECUTION_STATS_SAVE_START, updatedSpec.getOutputFileName(), productName);
		try {
			ReportsConfiguration config = reportsConfigurationRepository
					.findByProductNameAndOutputFileName(productName, updatedSpec.getOutputFileName()).orElse(null);
			if (config == null) {
				log.info(ReportsConstants.LOG_PARENT_REPORT_CONFIG_NOT_FOUND, productName,
						updatedSpec.getOutputFileName());
				return;
			}
			List<ReportSpec> specs = config.getReportSpecifications();
			if (specs == null || specs.isEmpty()) {
				log.info(ReportsConstants.LOG_NO_REPORT_SPECS_IN_PARENT, productName);
				return;
			}
			boolean replaced = false;
			for (int i = 0; i < specs.size(); i++) {
				ReportSpec s = specs.get(i);
				if (Objects.equals(s.getOutputFileName(), updatedSpec.getOutputFileName())) {
					s.setLastExecutedAt(updatedSpec.getLastExecutedAt());
					s.setTotalRuns(updatedSpec.getTotalRuns());
					s.setSuccessCount(updatedSpec.getSuccessCount());
					s.setSuccessRate(updatedSpec.getSuccessRate());
					replaced = true;
					break;
				}
			}
			if (!replaced) {
				log.info(ReportsConstants.LOG_REPORTSPEC_STATS_NOT_FOUND, updatedSpec.getOutputFileName());
			} else {
				config.setReportSpecifications(specs);
				reportsConfigurationRepository.update(config);
				log.info(ReportsConstants.LOG_EXECUTION_STATS_PERSISTED, updatedSpec.getOutputFileName(), productName,
						updatedSpec.getTotalRuns(), updatedSpec.getSuccessCount(), updatedSpec.getSuccessRate());
			}
		} catch (Exception e) {
			log.info(ReportsConstants.LOG_EXECUTION_STATS_PERSIST_FAILED, updatedSpec.getOutputFileName(), productName,
					e.getMessage(), e);
		}
	}

	/**
	 * Deletes temporary files if present.
	 */
	@Override
	public void deleteTempFileSafely(Path path) {
		try {
			if (path != null && Files.exists(path)) {
				Files.delete(path);
				log.info(ReportsConstants.LOG_TEMP_FILE_DELETED, path);
			}
		} catch (Exception e) {
			log.warn(ReportsConstants.LOG_TEMP_FILE_DELETE_FAILED, path, e);
		}
	}

	/**
	 * Throws if the report was cancelled.
	 */
	@Override
	public void checkCancellation(ReportsMetadata metadata) {
		if (Boolean.TRUE.equals(metadata.getCancellationRequested())) {
			throw new java.util.concurrent.CancellationException(ReportsConstants.ERR_JOB_CANCELLED);
		}
	}
}
