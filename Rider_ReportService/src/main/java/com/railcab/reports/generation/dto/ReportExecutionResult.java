package com.railcab.reports.generation.dto;

import java.time.Instant;

import com.railcab.reports.setup.reportsconfig.model.ReportSpec;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@AllArgsConstructor
@NoArgsConstructor
public class ReportExecutionResult {

	/** Absolute or temp file path */
	private String filePath;
	private ReportSpec spec;
	/** File size in bytes */
	private long fileSize;
	private long totalRecords;
	private long durationMs;
	private double tps;
	private double totalAmount;
	// private long estimatedTotalRecords;
	private long recordsProcessed;
	// private long estimatedRemainingMs;
	private Instant etaTimestamp;
	// private double avgTps;
	private String chunkDataStartDate;
	private String chunkDataEndDate;

	public ReportExecutionResult(String filePath, ReportSpec spec, long fileSize, long totalRecords, long durationMs,
								 double tps, double totalAmount, long recordsProcessed, Instant etaTimestamp) {
		this.filePath = filePath;
		this.spec = spec;
		this.fileSize = fileSize;
		this.totalRecords = totalRecords;
		this.durationMs = durationMs;
		this.tps = tps;
		this.totalAmount = totalAmount;
		this.recordsProcessed = recordsProcessed;
		this.etaTimestamp = etaTimestamp;
	}
}
