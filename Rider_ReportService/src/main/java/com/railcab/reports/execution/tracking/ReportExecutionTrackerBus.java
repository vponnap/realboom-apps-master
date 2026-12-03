package com.railcab.reports.execution.tracking;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.stereotype.Component;

import com.railcab.reports.constants.EnumHelper.ExecutionStatus;
import com.railcab.reports.constants.ReportsConstants;
import com.railcab.reports.generation.metadata.model.ReportExecutionStep;

import lombok.extern.slf4j.Slf4j;

@Slf4j
@Component
public class ReportExecutionTrackerBus {

	private final Map<String, ReportExecutionTracker> trackers = new ConcurrentHashMap<>();

	public ReportExecutionTracker createTracker(String productName, String reportName) {

		String correlationId = UUID.randomUUID().toString();

		ReportExecutionTracker tracker = new ReportExecutionTracker(correlationId, productName, reportName);

		trackers.put(correlationKey(productName, reportName, correlationId), tracker);

		log.info(ReportsConstants.LOG_TRACKER_CREATED, correlationKey(productName, reportName, correlationId),
				correlationId);

		return tracker;
	}

	public ReportExecutionTracker getTracker(String productName, String reportName, String correlationId) {

		return trackers.get(correlationKey(productName, reportName, correlationId));
	}

	public List<ReportExecutionStep> getSteps(String productName, String reportName, String correlationId) {

		ReportExecutionTracker tracker = getTracker(productName, reportName, correlationId);

		if (tracker == null) {
			throw new IllegalStateException(ReportsConstants.ERR_TRACKER_NOT_FOUND);
		}

		return tracker.getSteps();
	}

	public void markCompleted(String productName, String reportName, String correlationId) {
		ReportExecutionTracker tracker = getTracker(productName, reportName, correlationId);
		if (tracker != null) {
			tracker.setStatus(ExecutionStatus.COMPLETED);
		}
	}

	public void markFailed(String productName, String reportName, String correlationId, String reason) {
		ReportExecutionTracker tracker = getTracker(productName, reportName, correlationId);
		if (tracker != null) {
			tracker.setStatus(ExecutionStatus.FAILED);
			tracker.setFailureReason(reason);
		}
	}

	private String correlationKey(String productName, String reportName, String correlationId) {
		return productName + ReportsConstants.REPORT_TRACKER_KEY_SEPARATOR + reportName
				+ ReportsConstants.REPORT_TRACKER_KEY_SEPARATOR + correlationId;
	}

	/**
	 * Remove tracker from BUS after execution is completed or failed.
	 */
	public void removeTracker(String productName, String reportName, String correlationId) {
		String key = correlationKey(productName, reportName, correlationId);
		ReportExecutionTracker tracker = trackers.remove(key);
		if (tracker != null) {
			log.info(ReportsConstants.LOG_TRACKER_REMOVED, key, correlationId);
		} else {
			log.warn(ReportsConstants.LOG_TRACKER_REMOVE_MISSING, key);
		}
	}
}
