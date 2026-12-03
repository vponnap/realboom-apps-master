package com.railcab.reports.execution.delivery;

import java.util.concurrent.Executor;

import org.springframework.stereotype.Service;

import com.railcab.reports.constants.EnumHelper.DeliveryStatus;
import com.railcab.reports.constants.EnumHelper.RetryStatus;
import com.railcab.reports.constants.ReportsConstants;
import com.railcab.reports.generation.metadata.model.ReportsMetadata;
import com.railcab.reports.setup.systemconfig.model.SystemConfiguration;
import com.railcab.reports.setup.reportsconfig.model.ReportSpec;
import com.railcab.reports.notification.email.mailgun.EmailGunService;
import com.railcab.reports.generation.storage.s3.S3Service;
import com.railcab.reports.generation.storage.sftp.SFTPService;
import com.railcab.reports.notification.email.smtp.SMTPService;
import lombok.extern.slf4j.Slf4j;

@Service
@Slf4j
public class ReportDeliveryFacade {

	private final S3Service s3Service;
	private final SMTPService smtpService;
	private final EmailGunService mailGunService;
	private final SFTPService sftpService;

	public ReportDeliveryFacade(S3Service s3Service, SMTPService smtpService, EmailGunService mailGunService,
			SFTPService sftpService) {
		this.s3Service = s3Service;
		this.smtpService = smtpService;
		this.mailGunService = mailGunService;
		this.sftpService = sftpService;
	}

	public ReportsMetadata deliveryFallback(ReportsMetadata metadata, String productName, String fileName,
			byte[] fileBytes, ReportSpec spec, SystemConfiguration conf, Executor executor, Throwable ex) {
		log.error(ReportsConstants.LOG_DELIVERY_CIRCUIT_OPEN, metadata.getFileName(), ex.getMessage());
		metadata.setDeliveryStatus(DeliveryStatus.FAILED);
		metadata.setRetryable(true);
		metadata.setRetryStatus(RetryStatus.ELIGIBLE);
		metadata.setFailureReason(ReportsConstants.ERR_DELIVERY_CIRCUIT_OPEN_PREFIX + ex.getMessage());
		return metadata;
	}

}
