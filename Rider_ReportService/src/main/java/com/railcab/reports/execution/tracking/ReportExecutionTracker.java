package com.railcab.reports.execution.tracking;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import com.railcab.reports.constants.EnumHelper.ExecutionStatus;
import com.railcab.reports.constants.EnumHelper.ReportExecutionStage;
import com.railcab.reports.constants.EnumHelper.StepStatus;
import com.railcab.reports.constants.ReportsConstants;
import com.railcab.reports.generation.metadata.model.ReportExecutionStep;

import lombok.Data;

@Data
public class ReportExecutionTracker {

	private String correlationId;
	private String productName;
	private String reportName;
	private ExecutionStatus status; // <-- NEW FIELD
	private String failureReason;
	private boolean failureNotificationSent = false;

	private final List<ReportExecutionStep> steps = new ArrayList<>();

	public ReportExecutionTracker(String correlationId, String productName, String reportName) {
		this.correlationId = correlationId;
		this.productName = productName;
		this.reportName = reportName;
		this.status = ExecutionStatus.IN_PROGRESS;
	}

	public ReportExecutionStep start(ReportExecutionStage stage, String executedBy) {
		ReportExecutionStep step = new ReportExecutionStep();
		step.setStage(stage);
		step.setStatus(StepStatus.IN_PROGRESS);
		step.setStartTime(Instant.now());
		step.setExecutedBy(executedBy);
		step.setThreadName(Thread.currentThread().getName());
		steps.add(step);
		return step;
	}

	public void complete(ReportExecutionStep step, String message) {
		if (step == null) {
			throw new IllegalArgumentException(ReportsConstants.ERR_TRACKER_STEP_NULL_COMPLETED);
		}
		step.setMessage(message);
		step.markCompleted();
	}

	public void fail(ReportExecutionStep step, String error, boolean retryable) {
		if (step == null) {
			throw new IllegalArgumentException(ReportsConstants.ERR_TRACKER_STEP_NULL_FAILED);
		}
		step.setRetryAttempt(retryable);
		step.markFailed(error);
	}

	public List<ReportExecutionStep> getSteps() {
		return steps;
	}

	public void markCompleted() {
		this.status = ExecutionStatus.COMPLETED;
	}

}
