package com.railcab.reports.execution.pipeline;

import java.time.Instant;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.Executor;
import java.util.concurrent.TimeUnit;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Component;

import com.railcab.reports.constants.EnumHelper;
import com.railcab.reports.constants.EnumHelper.DeliveryStatus;
import com.railcab.reports.constants.EnumHelper.FileStatusEnum;
import com.railcab.reports.constants.EnumHelper.ProcessingStatus;
import com.railcab.reports.constants.EnumHelper.ReportExecutionStage;
import com.railcab.reports.constants.ReportsConstants;
import com.railcab.reports.dto.CommonResponseObject;
import com.railcab.reports.generation.delivery.dto.DeliveryResult;
import com.railcab.reports.generation.dto.ReportExecutionResult;
import com.railcab.reports.domain.events.ReportDomainEventPublisher;
import com.railcab.reports.execution.failure.ReportFailureMapping;
import com.railcab.reports.execution.failure.ReportFailureResolutionChain;
import com.railcab.reports.execution.queue.ReportLockService;
import com.railcab.reports.execution.tracking.ReportExecutionTracker;
import com.railcab.reports.setup.reportsconfig.model.ReportsConfiguration;
import com.railcab.reports.generation.metadata.model.ReportsMetadata;
import com.railcab.reports.setup.systemconfig.model.SystemConfiguration;
import com.railcab.reports.generation.metadata.model.ReportExecutionStep;
import com.railcab.reports.setup.reportsconfig.model.ReportSpec;
import com.railcab.reports.generation.metadata.ReportsMetadataStateMachine;
import com.railcab.reports.generation.config.ReportConfigService;
import com.railcab.reports.generation.data.ReportDataService;
import com.railcab.reports.generation.delivery.ReportDeliveryService;
import com.railcab.reports.generation.writer.ReportFileGenerator;
import com.railcab.reports.generation.metadata.ReportMetadataService;
import com.railcab.reports.util.report.ReportCronEvaluator;
import com.railcab.reports.util.report.ReportChunkFileNameBuilder;
import com.railcab.reports.util.report.ReportFileNameBuilder;
import com.railcab.reports.util.report.ReportFormatExecutionExpander;
import com.railcab.reports.util.report.ReportRowLimitResolver;
import com.railcab.reports.util.report.UnifiedDataIterator;

import lombok.extern.slf4j.Slf4j;

/**
 * Coordinates the end-to-end execution pipeline for a single report.
 */
@Component
@Lazy
@Slf4j
public class ReportExecutionPipeline {

	private final ReportExecutionLimiter limiter;
	private final ReportLockService lockService;
	private final ReportConfigService configService;
	private final ReportDataService dataService;
	private final ReportFileGenerator fileGenerator;
	private final ReportDeliveryService deliveryService;
	private final ReportMetadataService metadataService;
	private final ReportFileNameBuilder fileNameBuilder;
	private final ReportCronEvaluator cronEvaluator;
	private final Executor reportDispatchExecutor;
	private final Executor reportGenerationExecutor;
	private final Executor mongoExecutor;
	private final ReportDomainEventPublisher domainEventPublisher;
	private final ReportFailureResolutionChain failureResolutionChain;

	public ReportExecutionPipeline(ReportExecutionLimiter limiter, ReportLockService lockService,
			ReportConfigService configService, ReportDataService dataService, ReportFileGenerator fileGenerator,
			ReportDeliveryService deliveryService, ReportMetadataService metadataService,
			ReportFileNameBuilder fileNameBuilder, ReportCronEvaluator cronEvaluator,
			@Qualifier(ReportsConstants.BEAN_REPORTS_DISPATCH_EXECUTOR) Executor reportDispatchExecutor,
			@Qualifier(ReportsConstants.BEAN_REPORTS_GENERATION_EXECUTOR) Executor reportGenerationExecutor,
			@Qualifier(ReportsConstants.BEAN_MONGO_EXECUTOR) Executor mongoExecutor,
			ReportDomainEventPublisher domainEventPublisher,
			ReportFailureResolutionChain failureResolutionChain) {
		this.limiter = limiter;
		this.lockService = lockService;
		this.configService = configService;
		this.dataService = dataService;
		this.fileGenerator = fileGenerator;
		this.deliveryService = deliveryService;
		this.metadataService = metadataService;
		this.fileNameBuilder = fileNameBuilder;
		this.cronEvaluator = cronEvaluator;
		this.reportDispatchExecutor = reportDispatchExecutor;
		this.reportGenerationExecutor = reportGenerationExecutor;
		this.mongoExecutor = mongoExecutor;
		this.domainEventPublisher = domainEventPublisher;
		this.failureResolutionChain = failureResolutionChain;

	}

	/**
	 * Runs the end-to-end execution pipeline for a report.
	 */
	public void executeReport(ReportsConfiguration config, ReportSpec spec, String productName, LocalDateTime now,
			boolean skipCronCheck, ReportsMetadata metadata) {
		if (ReportFormatExecutionExpander.hasMultipleFormats(spec)) {
			boolean first = true;
			for (EnumHelper.ReportFormatEnum format : ReportFormatExecutionExpander.resolveFormats(spec)) {
				ReportSpec formatSpec = ReportFormatExecutionExpander.cloneForFormat(null, spec, format);
				executeReport(config, formatSpec, productName, now, skipCronCheck, first ? metadata : null);
				first = false;
			}
			return;
		}
		log.info(ReportsConstants.LOG_EXECUTION_START, spec.getOutputFileName(), productName, skipCronCheck);
		String lockKey = ReportsConstants.LOCK_KEY_PREFIX_REPORT_EXEC + productName + ReportsConstants.UNDERSCORE
				+ spec.getReportCode() + ReportsConstants.UNDERSCORE + spec.getVersion();
		// Diabled Temporary for Job Reports
		// if (!lockService.tryAcquire(lockKey, Duration.ofMinutes(60))) {
		// log.warn("Report already running, skipping | {}", lockKey);
		// return;
		// }
		ReportExecutionTracker tracker = new ReportExecutionTracker(UUID.randomUUID().toString(),
				config.getProductName(), spec.getOutputFileName());
		Instant pipelineStart = Instant.now();
		// Path reportPath = null;
		ReportExecutionStep step = tracker.start(ReportExecutionStage.CRON_CHECK,
				ReportsConstants.EXECUTION_TYPE_SCHEDULER);
		if (Boolean.FALSE.equals(spec.getActive())) {
			tracker.fail(step, ReportsConstants.USER_MSG_CRON_SKIP, false);
			persistStatus(metadata, tracker, pipelineStart, ProcessingStatus.CANCELLED, FileStatusEnum.FAILED,
					ReportsConstants.USER_MSG_CRON_SKIP, ReportsConstants.USER_CODE_CRON_SKIP);
			return;
		}
		if (!skipCronCheck && !cronEvaluator.shouldExecute(spec.getCronExpression(), now, spec.getLastExecutedAt())) {
			tracker.fail(step, ReportsConstants.USER_MSG_CRON_SKIP, false);
			persistStatus(metadata, tracker, pipelineStart, ProcessingStatus.CANCELLED, FileStatusEnum.FAILED,
					ReportsConstants.USER_MSG_CRON_SKIP, ReportsConstants.USER_CODE_CRON_SKIP);
			return;
		}
		tracker.complete(step, ReportsConstants.MSG_CRON_CHECK_PASSED);

		String fileName = fileNameBuilder.buildReportFileName(spec, productName);
		if (metadata == null) {
			metadata = metadataService.createMetadataRecord(spec, productName, fileName,
					ReportsConstants.EXECUTION_TYPE_SCHEDULER,null);

		}
		metadata.setFileName(fileName);
		metadata.setReportFormat(spec.getReportFormat());
		ReportsMetadataStateMachine.markInProgress(metadata);
		boolean permitAcquired = false;

		try {
			step = tracker.start(ReportExecutionStage.LOAD_SYSTEM_CONFIGURATION,
					ReportsConstants.EXECUTION_TYPE_SCHEDULER);
			SystemConfiguration systemConfig = configService.fetchSystemConfig(productName);
			if (systemConfig == null || Boolean.FALSE.equals(systemConfig.getActive())) {
				tracker.fail(step, ReportsConstants.USER_MSG_CONFIG_MISSING, false);
				persistStatus(metadata, tracker, pipelineStart, ProcessingStatus.FAILED, FileStatusEnum.FAILED,
						ReportsConstants.USER_MSG_CONFIG_MISSING, ReportsConstants.USER_CODE_CONFIG_MISSING);
				notifyFailure(productName, spec.getOutputFileName(), ReportsConstants.USER_CODE_CONFIG_MISSING,
						ReportsConstants.USER_MSG_CONFIG_MISSING, spec, systemConfig);
				return;
			}
			tracker.complete(step, ReportsConstants.MSG_SYSTEM_CONFIG_LOADED);

			try {
				permitAcquired = limiter.tryAcquire(productName, spec.getReportCode());
				if (!permitAcquired) {
					log.warn(ReportsConstants.LOG_CONCURRENCY_REJECTED, productName, spec.getOutputFileName());
					persistStatus(metadata, tracker, pipelineStart, ProcessingStatus.FAILED, FileStatusEnum.FAILED,
							ReportsConstants.USER_MSG_CONCURRENCY_BUSY, ReportsConstants.USER_CODE_CONCURRENCY_BUSY);
					return;
				}
				metadata.setSemaphorePermitsAtStart(limiter.availableGlobalPermits());
				log.debug(ReportsConstants.LOG_CONCURRENCY_PERMIT_ACQUIRED, spec.getOutputFileName());
			} catch (InterruptedException e) {
				Thread.currentThread().interrupt();
				log.error(ReportsConstants.LOG_CONCURRENCY_INTERRUPTED, spec.getOutputFileName(), e);
				persistStatus(metadata, tracker, pipelineStart, ProcessingStatus.FAILED, FileStatusEnum.FAILED,
						ReportsConstants.USER_MSG_CONCURRENCY_BUSY, ReportsConstants.USER_CODE_CONCURRENCY_BUSY);
				return;
			}

			metadataService.checkCancellation(metadata);
			// STEP 3 : COUNT Validation FROM Database for XLSX and PDF
			long totalRows = 0L;
            if ((spec.getReportFormat() == EnumHelper.ReportFormatEnum.XLSX
                || spec.getReportFormat() == EnumHelper.ReportFormatEnum.PDF)  && !Boolean.TRUE.equals(spec.getRelationalJoin()))  {
				CommonResponseObject countResponse = dataService.retrieveRowCount(systemConfig, spec, null);
				totalRows = extractFoundCount(countResponse);
				FormatFallbackDecision fallbackDecision = applyCsvFallbackIfLimitExceeded(spec, systemConfig,
						countResponse, tracker);
				if (fallbackDecision.applied()) {
					fileName = fileNameBuilder.buildReportFileName(spec, productName);
					metadata.setFileName(fileName);
					metadata.setReportFormat(spec.getReportFormat());
					applyFallbackContext(metadata, fallbackDecision);
				}
			}
			long xlsxRowsPerFileLimit = ReportRowLimitResolver.resolveXlsxFileRowLimit(spec, systemConfig);
			EnumHelper.XlsxOverflowMode xlsxOverflowMode =
					ReportRowLimitResolver.resolveXlsxOverflowMode(spec, systemConfig);
//			if ((spec.getReportFormat() == EnumHelper.ReportFormatEnum.XLSX
//					|| spec.getReportFormat() == EnumHelper.ReportFormatEnum.PDF && !Boolean.TRUE.equals(spec.getRelationalJoin()))
//					&& shouldValidateRowCount(spec, totalRows, xlsxRowsPerFileLimit, xlsxOverflowMode)) {
//				log.info("Row count validation triggered | reportCode={} | format={}", spec.getReportCode(),
//						spec.getReportFormat());
//				step = tracker.start(ReportExecutionStage.ROW_COUNT_VALIDATION, ReportsConstants.EXECUTION_TYPE_MANUAL);
//				long startTime = System.currentTimeMillis();
//				CompletableFuture<CommonResponseObject> countFuture = CompletableFuture.supplyAsync(() -> {
//					try {
//						log.info("Row count validation async execution started | reportCode={}", spec.getReportCode());
//						return dataService.rowDataValidation(systemConfig, spec,null);
//					} catch (Exception e) {
//						log.info("Row count validation async failed | reportCode={}", spec.getReportCode(), e);
//						throw new CompletionException(e);
//					}
//				}, mongoExecutor);
//				CommonResponseObject response = countFuture.join();
//				log.info("response {}", response);
//				long durationMs = System.currentTimeMillis() - startTime;
//				if (!response.isSuccess()) {
//					log.info(
//							"Row count validation FAILED | reportCode={} | format={} | statusCode={} | durationMs={} | message={}",
//							spec.getReportCode(), spec.getReportFormat(), response.getStatusCode(), durationMs,
//							response.getMessage());
//					tracker.fail(step, response.getMessage(), true);
//					persistStatus(metadata, tracker, pipelineStart, ProcessingStatus.FAILED, FileStatusEnum.FAILED,
//							response.getMessage(), "ROW_COUNT_EXCEEDED");
//					return;
//				}
//				log.info("Row count validation PASSED | reportCode={} | format={} | durationMs={}",
//						spec.getReportCode(), spec.getReportFormat(), durationMs);
//				tracker.complete(step, ReportsConstants.EXECUTION_TYPE_MANUAL);
//			}
			if (shouldGenerateChunkedXlsx(spec, totalRows, xlsxRowsPerFileLimit, xlsxOverflowMode)) {
				executeChunkedXlsxReport(config, spec, productName, systemConfig, metadata, tracker, pipelineStart,
						fileName, xlsxRowsPerFileLimit);
				return;
			}
			step = tracker.start(ReportExecutionStage.FETCH_REPORT_DATA, ReportsConstants.EXECUTION_TYPE_SCHEDULER);
			CompletableFuture<UnifiedDataIterator> dataFuture = CompletableFuture.supplyAsync(() -> {
				try {
					return dataService.fetchReportData(systemConfig, spec,null);
				} catch (Exception e) {
					throw new CompletionException(e);
				}
			}, mongoExecutor);
			UnifiedDataIterator dataSource;
			try {
				dataSource = dataFuture.join();
			} catch (Exception ex) {
				tracker.fail(step, ReportsConstants.USER_MSG_DATA_SOURCE_DOWN, true);
				metadata.setRetryable(true);
				persistStatus(metadata, tracker, pipelineStart, ProcessingStatus.FAILED, FileStatusEnum.FAILED,
						ReportsConstants.USER_MSG_DATA_SOURCE_DOWN, ReportsConstants.USER_CODE_DATA_SOURCE_DOWN);
				notifyFailure(productName, spec.getOutputFileName(), ReportsConstants.USER_CODE_DATA_SOURCE_DOWN,
						ReportsConstants.USER_MSG_DATA_SOURCE_DOWN, spec, systemConfig);
				// transient datasource outages should remain retryable without incrementing definition-level failure.
				return;
			}
			if (dataSource == null || !dataSource.hasData()) {
				tracker.fail(step, ReportsConstants.USER_MSG_NO_DATA, false);
				ReportExecutionStep noData = tracker.start(ReportExecutionStage.NO_DATA_EXIT,
						ReportsConstants.EXECUTION_TYPE_SCHEDULER);
				tracker.complete(noData, ReportsConstants.MSG_NO_RECORDS_FOUND);
				metadataService.failAndReturn(metadata, spec, productName, ReportsConstants.USER_MSG_NO_DATA);
				metadata.setFailureCode(ReportsConstants.USER_CODE_NO_DATA);
				metadataService.persistExecution(metadata, tracker, pipelineStart);
				try {
					deliveryService.sendFailureNotification(productName, spec.getOutputFileName(),
							ReportsConstants.USER_CODE_NO_DATA, ReportsConstants.USER_MSG_NO_DATA, spec, systemConfig);
				} catch (Exception ignored) {
				}
				return;
			}
			tracker.complete(step, ReportsConstants.MSG_MONGO_DATA_FETCHED);

			metadataService.checkCancellation(metadata);
			step = tracker.start(ReportExecutionStage.GENERATE_REPORT, ReportsConstants.EXECUTION_TYPE_SCHEDULER);
			ReportsMetadata finalMetadata = metadata;
			String finalFileName = fileName;
			ReportExecutionResult reportExecutionResult;
			try {
				reportExecutionResult = CompletableFuture.supplyAsync(() -> {
					try {
						return fileGenerator.generateReportSync(dataSource, systemConfig, spec, finalFileName, finalMetadata,
								productName);
					} catch (Exception e) {
						throw new RuntimeException(e);
					}
				}, reportGenerationExecutor).join();
			} catch (Exception ex) {
				ReportFailureMapping failure = failureResolutionChain.resolve(ex, ReportsConstants.USER_MSG_GENERATION_ERROR,
						ReportsConstants.USER_CODE_GENERATION_ERROR);
				String userMsg = failure.userMessage();
				String userCode = failure.userCode();
				metadata.setRetryable(failure.retryable());
				ReportExecutionStep failed = tracker.start(ReportExecutionStage.EXECUTION_FAILED,
						ReportsConstants.EXECUTION_TYPE_SCHEDULER);
				tracker.fail(failed, userMsg, false);
				persistStatus(metadata, tracker, pipelineStart, ProcessingStatus.FAILED, FileStatusEnum.FAILED,
						userMsg, userCode);
				notifyFailure(productName, fileName, userCode, userMsg, spec, systemConfig);
				if (!failure.retryable()) {
					markSpecFailure(spec, productName);
				}
				return;
			}
			tracker.complete(step, ReportsConstants.TRACKER_REPORT_STREAMING_COMPLETED);
			long fileSize = reportExecutionResult.getFileSize();
			String filePath = reportExecutionResult.getFilePath();
			step.setBytesProcessed(fileSize);
			metadata.setTotalRecordsProcessed(reportExecutionResult.getTotalRecords());
			metadata.setTps(reportExecutionResult.getTps());
			ReportsMetadataStateMachine.markGenerated(metadata);
			tracker.complete(step, ReportsConstants.REPORT_GENERATED_MSG);
			metadata.setFileSizeBytes(fileSize);

			step = tracker.start(ReportExecutionStage.FILE_SIZE_EVALUATED, ReportsConstants.EXECUTION_TYPE_SCHEDULER);
			tracker.complete(step, ReportsConstants.MSG_FILE_SIZE_PREFIX + fileSize);

			metadataService.checkCancellation(metadata);
			DeliveryResult deliveryResult;
			String finalDeliveryFileName = fileName;
			try {
				deliveryResult = CompletableFuture
						.supplyAsync(() -> deliveryService.sendToCommunicationChannelSync(productName, finalDeliveryFileName,
								filePath, spec, systemConfig, tracker), reportDispatchExecutor)
						.orTimeout(60, TimeUnit.SECONDS).join();
			} catch (Exception ex) {
				ReportFailureMapping failure = failureResolutionChain.resolve(ex, ReportsConstants.USER_MSG_DELIVERY_ERROR,
						ReportsConstants.USER_CODE_DELIVERY_ERROR);
				String userMsg = failure.userMessage();
				String userCode = failure.userCode();
				metadata.setRetryable(failure.retryable());
				ReportExecutionStep failed = tracker.start(ReportExecutionStage.EXECUTION_FAILED,
						ReportsConstants.EXECUTION_TYPE_SCHEDULER);
				tracker.fail(failed, userMsg, true);
				persistStatus(metadata, tracker, pipelineStart, ProcessingStatus.FAILED, FileStatusEnum.FAILED,
						userMsg, userCode);
				notifyFailure(productName, fileName, userCode, userMsg, spec, systemConfig);
				if (!failure.retryable()) {
					markSpecFailure(spec, productName);
				}
				return;
			}
			// reportPath = Paths.get(reportExecutionResult.getFilePath());
			deliveryService.applyDeliveryResult(metadata, deliveryResult);
			metadataService.persistExecution(metadata, tracker, pipelineStart);
			metadata.setFileSizeBytes(deliveryResult.getFileSize());
			ReportsMetadataStateMachine.markSuccess(metadata);
			metadataService.markExecutionSuccess(spec);
			metadataService.saveUpdatedSpecToConfiguration(spec, productName);
			String notifyUser = config.getCreatedBy();

			if (notifyUser != null) {
				domainEventPublisher.publishUserNotification(notifyUser, "Scheduled Report Succeeded",
						"Your scheduled report '" + spec.getOutputFileName() + "' completed successfully.",
						ReportsConstants.NOTIFICATION_CATEGORY_REPORTS, ReportsConstants.STATUS_SUCCESS);
			}

		} catch (Exception e) {
			log.error(ReportsConstants.LOG_REPORT_EXECUTION_FAILED, spec.getOutputFileName(), e);
			ReportExecutionStep failed = tracker.start(ReportExecutionStage.EXECUTION_FAILED,
					ReportsConstants.EXECUTION_TYPE_SCHEDULER);
			ReportFailureMapping failure = failureResolutionChain.resolve(e, ReportsConstants.USER_MSG_GENERATION_ERROR,
					ReportsConstants.USER_CODE_GENERATION_ERROR);
			String userMsg = failure.userMessage();
			String userCode = failure.userCode();
			metadata.setRetryable(failure.retryable());
			tracker.fail(failed, userMsg, false);
			persistStatus(metadata, tracker, pipelineStart, ProcessingStatus.FAILED, FileStatusEnum.FAILED, userMsg,
					userCode);
			notifyFailure(productName, spec.getOutputFileName(), userCode, userMsg, spec,
					configService.fetchSystemConfig(productName));
			if (!failure.retryable()) {
				markSpecFailure(spec, productName);
			}
			String notifyUser = config.getCreatedBy();

			if (notifyUser != null) {
				domainEventPublisher.publishUserNotification(notifyUser, "Scheduled Report Failed",
						"Your scheduled report '" + spec.getOutputFileName() + "' failed during execution.",
						ReportsConstants.NOTIFICATION_CATEGORY_REPORTS, ReportsConstants.STATUS_FAILED);
			}

		} finally {
			if (permitAcquired) {
				limiter.release(productName, spec.getReportCode());
				log.debug(ReportsConstants.LOG_CONCURRENCY_PERMIT_RELEASED, spec.getOutputFileName());
			}
		}
	}

	/**
	 * Checks if execution should be skipped based on status and cron.
	 */
	private boolean shouldSkipExecution(ReportSpec spec, LocalDateTime now, boolean skipCronCheck) {
		if (Boolean.FALSE.equals(spec.getActive())) {
			log.info(ReportsConstants.LOG_SKIP_INACTIVE_SPEC, spec.getOutputFileName());
			return true;
		}
		if (!skipCronCheck) {
			if (!cronEvaluator.shouldExecute(spec.getCronExpression(), now, spec.getLastExecutedAt())) {
				log.info(ReportsConstants.LOG_CRON_CHECK_FAILED_SPEC, spec.getOutputFileName());
				return true;
			}
		}
		return false;
	}

	private void persistStatus(ReportsMetadata metadata, ReportExecutionTracker tracker, Instant pipelineStart,
			ProcessingStatus processingStatus, FileStatusEnum fileStatus, String failureReason, String failureCode) {
		if (metadata == null) {
			return;
		}
		if (processingStatus == ProcessingStatus.CANCELLED) {
			ReportsMetadataStateMachine.markCancelled(metadata, failureReason, failureCode);
		} else if (processingStatus == ProcessingStatus.FAILED) {
			ReportsMetadataStateMachine.markFailed(metadata, fileStatus, failureReason, failureCode);
		} else if (processingStatus == ProcessingStatus.IN_PROGRESS) {
			ReportsMetadataStateMachine.markInProgress(metadata);
		} else if (processingStatus == ProcessingStatus.GENERATED) {
			ReportsMetadataStateMachine.markGenerated(metadata);
		} else if (processingStatus == ProcessingStatus.SUCCESS) {
			ReportsMetadataStateMachine.markSuccess(metadata);
		} else {
			metadata.setProcessingStatus(processingStatus);
			metadata.setFileStatus(fileStatus);
			metadata.setFailureReason(failureReason);
			metadata.setFailureCode(failureCode);
		}
		metadataService.persistExecution(metadata, tracker, pipelineStart);
	}

	private void notifyFailure(String productName, String fileName, String userCode, String userMsg, ReportSpec spec,
			SystemConfiguration systemConfig) {
		try {
			deliveryService.sendFailureNotification(productName, fileName, userCode, userMsg, spec, systemConfig);
		} catch (Exception ignored) {
		}
	}

	private void markSpecFailure(ReportSpec spec, String productName) {
		metadataService.markExecutionFailure(spec);
		metadataService.saveUpdatedSpecToConfiguration(spec, productName);
	}

	private void executeChunkedXlsxReport(ReportsConfiguration config, ReportSpec spec, String productName,
			SystemConfiguration systemConfig, ReportsMetadata firstChunkMetadata, ReportExecutionTracker tracker,
			Instant pipelineStart, String baseFileName, long xlsxChunkRowLimit) {
		long totalRows = retrieveTotalRows(systemConfig, spec);
		int totalChunks = (int) Math.ceil((double) totalRows / xlsxChunkRowLimit);
		log.info("Scheduled XLSX chunked generation started | report={} | totalRows={} | chunkSize={} | totalChunks={}",
				spec.getOutputFileName(), totalRows, xlsxChunkRowLimit, totalChunks);

		ReportExecutionStep fetchStep = tracker.start(ReportExecutionStage.FETCH_REPORT_DATA,
				ReportsConstants.EXECUTION_TYPE_SCHEDULER);
		UnifiedDataIterator dataSource = CompletableFuture.supplyAsync(() -> dataService.fetchReportData(systemConfig,
				spec, null), mongoExecutor).join();
		if (dataSource == null || !dataSource.hasData()) {
			tracker.fail(fetchStep, ReportsConstants.USER_MSG_NO_DATA, false);
			metadataService.failAndReturn(firstChunkMetadata, spec, productName, ReportsConstants.USER_MSG_NO_DATA);
			return;
		}
		tracker.complete(fetchStep, ReportsConstants.MSG_MONGO_DATA_FETCHED);

		boolean dataSourceClosed = false;
		try {
			for (int chunkIndex = 1; chunkIndex <= totalChunks; chunkIndex++) {
				long startRow = ((long) (chunkIndex - 1) * xlsxChunkRowLimit) + 1;
				long endRow = Math.min((long) chunkIndex * xlsxChunkRowLimit, totalRows);
				String chunkFileName = ReportChunkFileNameBuilder.buildStorageChunkFileName(baseFileName, chunkIndex,
						totalChunks, startRow, endRow);
				boolean closeAfterChunk = chunkIndex == totalChunks;
				ReportsMetadata chunkMetadata = chunkIndex == 1
						? firstChunkMetadata
						: metadataService.createMetadataRecord(spec, productName, chunkFileName,
								ReportsConstants.EXECUTION_TYPE_SCHEDULER, null);
				chunkMetadata.setFileName(chunkFileName);
				chunkMetadata.setReportFormat(spec.getReportFormat());
				ReportsMetadataStateMachine.markInProgress(chunkMetadata);

				ReportExecutionStep generateStep = tracker.start(ReportExecutionStage.GENERATE_REPORT,
						ReportsConstants.EXECUTION_TYPE_SCHEDULER);
				ReportsMetadata finalChunkMetadata = chunkMetadata;
				ReportExecutionResult executionResult = CompletableFuture.supplyAsync(() -> {
					try {
						return fileGenerator.generateReportChunkSync(dataSource, systemConfig, spec, chunkFileName,
								finalChunkMetadata, productName, xlsxChunkRowLimit, closeAfterChunk);
					} catch (Exception e) {
						throw new RuntimeException(e);
					}
				}, reportGenerationExecutor).join();
				dataSourceClosed = closeAfterChunk;
				generateStep.setBytesProcessed(executionResult.getFileSize());
				chunkMetadata.setTotalRecordsProcessed(executionResult.getTotalRecords());
				chunkMetadata.setTps(executionResult.getTps());
				String metadataFileName = ReportChunkFileNameBuilder.buildMetadataChunkFileName(baseFileName,
						chunkIndex, totalChunks, executionResult.getChunkDataStartDate(),
						executionResult.getChunkDataEndDate(), chunkFileName);
				chunkMetadata.setFileName(metadataFileName);
				ReportsMetadataStateMachine.markGenerated(chunkMetadata);
				tracker.complete(generateStep, ReportsConstants.REPORT_GENERATED_MSG);

				ReportExecutionStep sizeStep = tracker.start(ReportExecutionStage.FILE_SIZE_EVALUATED,
						ReportsConstants.EXECUTION_TYPE_SCHEDULER);
				sizeStep.setRecordsProcessed(executionResult.getTotalRecords());
				tracker.complete(sizeStep, ReportsConstants.MSG_FILE_SIZE_PREFIX + executionResult.getFileSize());

				String finalChunkFileName = chunkFileName;
				DeliveryResult deliveryResult = CompletableFuture.supplyAsync(() -> deliveryService
						.sendToCommunicationChannelSync(productName, finalChunkFileName, executionResult.getFilePath(),
								spec, systemConfig, tracker), reportDispatchExecutor).join();
				deliveryService.applyDeliveryResult(chunkMetadata, deliveryResult);
				chunkMetadata.setFileSizeBytes(deliveryResult.getFileSize());
				ReportsMetadataStateMachine.markSuccess(chunkMetadata);
				metadataService.persistExecution(chunkMetadata, tracker, pipelineStart);
				log.info("Scheduled chunk generated | s3FileName={} | metadataFileName={} | records={} | dataDateRange={} to {}",
						chunkFileName, metadataFileName, executionResult.getTotalRecords(),
						executionResult.getChunkDataStartDate(), executionResult.getChunkDataEndDate());
			}
		} finally {
			if (!dataSourceClosed) {
				dataSource.close();
			}
		}

		metadataService.markExecutionSuccess(spec);
		metadataService.saveUpdatedSpecToConfiguration(spec, productName);
		String notifyUser = config.getCreatedBy();
		if (notifyUser != null) {
			domainEventPublisher.publishUserNotification(notifyUser, "Scheduled Report Succeeded",
					"Your scheduled report '" + spec.getOutputFileName() + "' completed successfully.",
					ReportsConstants.NOTIFICATION_CATEGORY_REPORTS, ReportsConstants.STATUS_SUCCESS);
		}
	}

	private long retrieveTotalRows(SystemConfiguration systemConfig, ReportSpec spec) {
		CommonResponseObject response = dataService.retrieveRowCount(systemConfig, spec, null);
		return extractFoundCount(response);
	}

	private boolean shouldGenerateChunkedXlsx(ReportSpec spec, long totalRows, long xlsxRowsPerFileLimit,
			EnumHelper.XlsxOverflowMode xlsxOverflowMode) {
		return spec.getReportFormat() == EnumHelper.ReportFormatEnum.XLSX
				&& xlsxOverflowMode == EnumHelper.XlsxOverflowMode.MULTIPLE_FILES
				&& totalRows > xlsxRowsPerFileLimit;
	}

	private boolean shouldValidateRowCount(ReportSpec spec, long totalRows, long xlsxRowsPerFileLimit,
			EnumHelper.XlsxOverflowMode xlsxOverflowMode) {
		if (spec.getReportFormat() != EnumHelper.ReportFormatEnum.XLSX) {
			return true;
		}
		return xlsxOverflowMode == EnumHelper.XlsxOverflowMode.CSV_FALLBACK || totalRows <= xlsxRowsPerFileLimit;
	}

	private FormatFallbackDecision applyCsvFallbackIfLimitExceeded(ReportSpec spec, SystemConfiguration systemConfig,
			CommonResponseObject rowCountResponse,
			ReportExecutionTracker tracker) {
		EnumHelper.ReportFormatEnum requestedFormat = spec.getReportFormat();
		if (requestedFormat != EnumHelper.ReportFormatEnum.XLSX && requestedFormat != EnumHelper.ReportFormatEnum.PDF) {
			return FormatFallbackDecision.notApplied(requestedFormat);
		}
		if (requestedFormat == EnumHelper.ReportFormatEnum.XLSX
				&& ReportRowLimitResolver.resolveXlsxOverflowMode(spec, systemConfig)
				!= EnumHelper.XlsxOverflowMode.CSV_FALLBACK) {
			return FormatFallbackDecision.notApplied(requestedFormat);
		}
		long found = extractFoundCount(rowCountResponse);
		Long allowed = extractAllowedCount(rowCountResponse);
		if (allowed == null || found <= allowed) {
			return FormatFallbackDecision.notApplied(requestedFormat);
		}

		String reason = "Requested " + requestedFormat + " was switched to CSV because row count " + found
				+ " exceeded configured " + requestedFormat + " limit " + allowed;
		ReportExecutionStep step = tracker.start(ReportExecutionStage.REPORT_FORMAT_FALLBACK,
				ReportsConstants.EXECUTION_TYPE_SCHEDULER);
		spec.setReportFormat(EnumHelper.ReportFormatEnum.CSV);
		tracker.complete(step, reason);
		log.warn("Report format fallback applied | report={} | requestedFormat={} | actualFormat=CSV | found={} | allowed={}",
				spec.getOutputFileName(), requestedFormat, found, allowed);
		return new FormatFallbackDecision(true, requestedFormat, EnumHelper.ReportFormatEnum.CSV, reason, found, allowed);
	}

	private long extractFoundCount(CommonResponseObject response) {
		if (response != null && response.getResponseObject() instanceof Map<?, ?> map) {
			Object found = map.get("found");
			if (found instanceof Number number) {
				return number.longValue();
			}
		}
		return 0L;
	}

	private Long extractAllowedCount(CommonResponseObject response) {
		if (response != null && response.getResponseObject() instanceof Map<?, ?> map) {
			Object allowed = map.get("allowed");
			if (allowed instanceof Number number) {
				return number.longValue();
			}
		}
		return null;
	}

	private void applyFallbackContext(ReportsMetadata metadata, FormatFallbackDecision fallbackDecision) {
		if (metadata == null || fallbackDecision == null || !fallbackDecision.applied()) {
			return;
		}
		Map<String, Object> context = metadata.getExecutionContext() == null
				? new HashMap<>()
				: new HashMap<>(metadata.getExecutionContext());
		context.put("formatFallbackApplied", true);
		context.put("requestedReportFormat", fallbackDecision.requestedFormat().name());
		context.put("actualReportFormat", fallbackDecision.actualFormat().name());
		context.put("formatFallbackReason", fallbackDecision.reason());
		context.put("formatFallbackFoundRows", fallbackDecision.foundRows());
		context.put("formatFallbackAllowedRows", fallbackDecision.allowedRows());
		metadata.setExecutionContext(context);
	}

	private record FormatFallbackDecision(boolean applied, EnumHelper.ReportFormatEnum requestedFormat,
			EnumHelper.ReportFormatEnum actualFormat, String reason, long foundRows, Long allowedRows) {
		private static FormatFallbackDecision notApplied(EnumHelper.ReportFormatEnum requestedFormat) {
			return new FormatFallbackDecision(false, requestedFormat, requestedFormat, null, 0L, null);
		}
	}
}
