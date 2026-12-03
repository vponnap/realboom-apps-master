package com.railcab.reports.generation.delivery;

import java.time.Duration;
import java.time.Instant;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Service;

import com.railcab.reports.constants.EnumHelper.DeliveryStatus;
import com.railcab.reports.constants.ReportsConstants;
import com.railcab.reports.generation.delivery.dto.DeliveryResult;
import com.railcab.reports.constants.EnumHelper.ReportExecutionStage;
import com.railcab.reports.generation.metadata.model.ReportExecutionStep;
import com.railcab.reports.execution.tracking.ReportExecutionTracker;
import com.railcab.reports.generation.metadata.model.ReportsMetadata;
import com.railcab.reports.setup.systemconfig.model.SystemConfiguration;
import com.railcab.reports.setup.reportsconfig.model.ReportSpec;
import com.railcab.reports.generation.delivery.storage.ReportArtifactStagingService;
import com.railcab.reports.notification.service.ReportCommunicationNotificationService;
import com.railcab.reports.generation.delivery.ReportDeliveryService;
import com.railcab.reports.generation.delivery.sftp.ReportSftpDispatchService;
import com.railcab.reports.generation.storage.s3.S3Service;

import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import io.github.resilience4j.retry.annotation.Retry;
import jakarta.mail.MessagingException;
import lombok.extern.slf4j.Slf4j;
import com.railcab.reports.generation.orchestration.ReportGenerationOrchestratorHelperImpl;


/**
 * Uploads report artifacts and delivers them over configured channels.
 */
@Service
@Lazy
@Slf4j
public class ReportDeliveryServiceImpl implements ReportDeliveryService {

	private final S3Service s3Service;
	private final ReportGenerationOrchestratorHelperImpl helperService;
	private final ReportCommunicationNotificationService reportCommunicationNotifier;
	private final ReportArtifactStagingService artifactStorageService;
	private final ReportSftpDispatchService reportSftpDeliveryService;

	public ReportDeliveryServiceImpl(S3Service s3Service,
			ReportGenerationOrchestratorHelperImpl helperService,
			ReportCommunicationNotificationService reportCommunicationNotifier,
			ReportArtifactStagingService artifactStorageService,
			ReportSftpDispatchService reportSftpDeliveryService) {
		this.s3Service = s3Service;
		this.helperService=helperService;
		this.reportCommunicationNotifier = reportCommunicationNotifier;
		this.artifactStorageService = artifactStorageService;
		this.reportSftpDeliveryService = reportSftpDeliveryService;
	}


	@Retry(name = ReportsConstants.RETRY_REPORT_DELIVERY)
	@CircuitBreaker(name = ReportsConstants.CB_REPORT_DELIVERY, fallbackMethod = ReportsConstants.FALLBACK_DELIVERY_METHOD)
	@Override
	/**
	 * Uploads and delivers the report using configured channels.
	 */
	public DeliveryResult sendToCommunicationChannelSync(String productName, String fileName, String reportFile,
			ReportSpec spec, SystemConfiguration conf, ReportExecutionTracker tracker) {
		log.info("========== DELIVERY METHOD STARTED ==========");
		log.info("Product: {}", productName);
		log.info("FileName: {}", fileName);
		log.info("ReportFile: {}", reportFile);
		log.info("Recipients: {}", spec.getEmailRecipients());
		log.info("CC Recipients: {}", spec.getEmailCcRecipients());
		DeliveryResult result = new DeliveryResult();
		Instant deliveryStart = Instant.now();
		ReportExecutionStep step;
		try {
			log.info(ReportsConstants.LOG_DELIVERY_STORE_START);
			step = tracker.start(ReportExecutionStage.DELIVERY_STORE_FILE, ReportsConstants.EXECUTION_TYPE_SCHEDULER);
			ReportArtifactStagingService.StagedArtifact staged = artifactStorageService
					.stageToS3(productName, fileName, reportFile, conf);
			String s3Path = staged.s3Path();
			long fileSize = staged.fileSize();
			result.setFileSize(fileSize);
			result.setFilePath(s3Path);
			result.setDeliveryStatus(DeliveryStatus.UPLOADED);
			tracker.complete(step, ReportsConstants.TRACKER_FILE_STORED_S3_PREFIX + s3Path);
			log.info(ReportsConstants.LOG_DELIVERY_STEP_COMPLETE);
			log.info(ReportsConstants.LOG_DELIVERY_START_DELIVER);
			log.info("About to call deliverFromS3()");
			log.info("S3 Path: {}", s3Path);
			log.info("File Size: {}", fileSize);

			deliverFromS3(productName, fileName, s3Path, fileSize, spec, conf, tracker);
			log.info(ReportsConstants.LOG_DELIVERY_DELIVER_DONE);
			result.setDeliveryStatus(DeliveryStatus.SENT);
			long durationMs = Duration.between(deliveryStart, Instant.now()).toMillis();
			log.info(ReportsConstants.LOG_DELIVERY_SUCCESS, productName, fileName, durationMs);
			return result;
		} catch (Exception e) {
			log.error(ReportsConstants.LOG_DELIVERY_FAILED, productName, fileName, e.getMessage(), e);
		}
		log.warn(ReportsConstants.LOG_DELIVERY_END_FAILURE, productName, fileName);
		return result;
	}

	@Override
	/**
	 * Updates metadata with delivery results.
	 */
	public void applyDeliveryResult(ReportsMetadata metadata, DeliveryResult result) {
		metadata.setDeliveryStatus(result.getDeliveryStatus());
		metadata.setFilePath(result.getFilePath());
		metadata.setFailureReason(result.getFailureReason());
		metadata.setRetryable(result.isRetryable());
		metadata.setRetryStatus(result.getRetryStatus());
	}

	/**
	 * Delivers the report from S3 via SFTP or email.
	 */
	private void deliverFromS3(String productName, String fileName, String s3Path, long fileSize, ReportSpec spec,
			SystemConfiguration conf, ReportExecutionTracker tracker) throws Exception {
		log.info("========== INSIDE deliverFromS3 ==========");
		log.info("Delivery Channel Recipients: {}", spec.getEmailRecipients());
		log.info("Delivery Channel CC: {}", spec.getEmailCcRecipients());

		reportSftpDeliveryService.deliverFromS3IfConfigured(productName, fileName, s3Path, fileSize, spec, conf, tracker);
		String objectKey = helperService.extractS3ObjectKey(s3Path);
		String presignedUrl = s3Service.generatePresignedUrl(productName, objectKey,
				conf.getFileStorageInfo());
		reportCommunicationNotifier.notifyReportGenerated(spec, presignedUrl);
	}

	/**
	 * Sends a report email with attachment or link.
	 */
	@Override
	public void sendEmailGeneric(String productName, String fileName, byte[] fileBytes, String storedPath,
			boolean attach, ReportSpec spec, SystemConfiguration conf) throws MessagingException {
		// Intentionally no-op: active delivery notifications are handled via NMS events.
	}

	@Override
	public void sendFailureNotification(String productName, String fileName, String failureCode, String failureMessage,
			ReportSpec spec, SystemConfiguration conf) throws MessagingException {
		log.info("spec..........{}", spec);
		reportCommunicationNotifier.notifyReportFailure(spec, failureCode, failureMessage);
	}

	/**
	 * Fallback handler for delivery failures.
	 */
	private DeliveryResult deliveryFallback(String productName, String fileName, String reportFile, ReportSpec spec,
			SystemConfiguration conf, ReportExecutionTracker tracker, Throwable ex) {
		log.error(ReportsConstants.LOG_DELIVERY_FALLBACK, fileName, ex);
		DeliveryResult result = new DeliveryResult();
		result.setDeliveryStatus(DeliveryStatus.FAILED);
		result.setFailureReason(ex.getMessage());
		result.setRetryable(true);
		result.setRetryStatus(com.railcab.reports.constants.EnumHelper.RetryStatus.ELIGIBLE);
		return result;
	}
}
