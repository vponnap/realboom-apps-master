package com.railcab.reports.generation.metadata.model;

import com.railcab.reports.constants.ReportsConstants;
import java.io.Serializable;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

import com.fasterxml.jackson.annotation.JsonPropertyDescription;
import com.railcab.reports.constants.EnumHelper.ExecutionStatus;
import com.railcab.reports.constants.EnumHelper.MailProvidersEnum;
import com.railcab.reports.constants.EnumHelper.ReportExecutionStage;
import com.railcab.reports.constants.EnumHelper.StepStatus;
import com.railcab.reports.constants.EnumHelper.StorageCategoryEnum;

import lombok.Data;

@Data
public class ReportExecutionStep implements Serializable {
	private static final long serialVersionUID = 1L;

	private static final ZoneId IST_ZONE = ZoneId.of(ReportsConstants.ZONE_ASIA_KOLKATA);

	private static final DateTimeFormatter DATE_TIME_FORMATTER = DateTimeFormatter.ofPattern(ReportsConstants.DATE_TIME_FORMAT_YYYY_MM_DD_HH_MM_SS);

	/* ========================= STEP IDENTITY ========================= */
	@JsonPropertyDescription("Stage of the report execution")
	private ReportExecutionStage stage;

	@JsonPropertyDescription("Status of the execution step (e.g., IN_PROGRESS, COMPLETED, FAILED)")
	private StepStatus status;

	/* ========================= TIMING ========================= */
	@JsonPropertyDescription("Start time of the execution step")
	private Instant startTime;

	@JsonPropertyDescription("End time of the execution step")
	private Instant endTime;

	@JsonPropertyDescription("Duration of the execution step in milliseconds")
	private Long durationMs;

	/* ========================= METRICS ========================= */
	@JsonPropertyDescription("Number of records processed during this execution step")
	private Long recordsProcessed;

	@JsonPropertyDescription("Number of bytes processed during this execution step")
	private Long bytesProcessed;

	/* ========================= DELIVERY CONTEXT ========================= */
	@JsonPropertyDescription("Delivery channel used for this step (e.g., EMAILGUN, SMTP)")
	private MailProvidersEnum deliveryChannel;

	@JsonPropertyDescription("Storage channel used for this step (e.g., CLOUD, SFTP)")
	private StorageCategoryEnum storageChannel;

	@JsonPropertyDescription("Remote path where the output of this step is stored")
	private String remotePath;

	/* ========================= EXECUTION INFO ========================= */
	@JsonPropertyDescription("User or system that executed this step")
	private String executedBy;

	@JsonPropertyDescription("Name of the thread that ran this execution step")
	private String threadName;

	@JsonPropertyDescription("Name of the node (Pod/VM) where this step executed")
	private String nodeName;

	/* ========================= ERROR HANDLING ========================= */
	@JsonPropertyDescription("Message logged during execution or error message if any")
	private String message;

	@JsonPropertyDescription("Reason for the error if the step failed")
	private String errorReason;

	@JsonPropertyDescription("Indicates whether a retry attempt was made for this step")
	private Boolean retryAttempt;

	@JsonPropertyDescription("Attempt number of this execution step, useful for retries")
	private Integer attemptNumber;



	private String failureReason;

	public void markCompleted() {
		this.status = StepStatus.COMPLETED;
		this.endTime = Instant.now();
		if (startTime != null && endTime != null) {
			this.durationMs = Duration.between(startTime, endTime).toMillis();
		} else {
			this.durationMs = 0L;
		}
	}

	public void markFailed(String error) {
		this.status = StepStatus.FAILED;
		this.errorReason = error;
		this.endTime = Instant.now();
		if (startTime != null && endTime != null) {
			this.durationMs = Duration.between(startTime, endTime).toMillis();
		} else {
			this.durationMs = 0L;
		}
	}


}
