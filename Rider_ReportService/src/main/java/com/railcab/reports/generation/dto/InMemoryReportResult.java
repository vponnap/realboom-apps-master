package com.railcab.reports.generation.dto;

import com.railcab.reports.constants.EnumHelper.ReportFormatEnum;

import lombok.AllArgsConstructor;
import lombok.Data;

@AllArgsConstructor
@Data
public class InMemoryReportResult {

	private final String filename;
	private final ReportFormatEnum format;
	private final byte[] fileBytes;
	private final long recordCount;
	private final long durationMs;
	private final double tps;
}
