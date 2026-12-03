package com.railcab.reports.generation.etl;

import java.time.LocalDate;
import java.util.List;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonPropertyDescription;
import com.railcab.reports.constants.EnumHelper.ReportFormatEnum;
import com.railcab.reports.constants.EnumHelper.StorageCategoryEnum;
import com.railcab.reports.setup.reportsconfig.model.SearchFilterRequest;

import lombok.Data;

@Data
@JsonInclude(JsonInclude.Include.NON_NULL)
public class EtlReportTriggerRequest {

	@JsonPropertyDescription("Product whose configured report should run after ETL completion.")
	private String productName;

	@JsonPropertyDescription("Stable report code to trigger.")
	private String reportCode;

	@JsonPropertyDescription("Report version to trigger. Defaults to configured version resolution when omitted.")
	private Integer reportVersion;

	@JsonPropertyDescription("Fallback report name when reportCode is not supplied.")
	private String outputFileName;

	@JsonPropertyDescription("ETL job identifier for traceability.")
	private String etlJobId;

	@JsonPropertyDescription("ETL job name expected by the report configuration, when configured.")
	private String etlJobName;

	@JsonPropertyDescription("ETL completion status. Only SUCCESS triggers report generation.")
	private String etlStatus;

	@JsonPropertyDescription("Runtime data range start date for the generated report.")
	private LocalDate fromDate;

	@JsonPropertyDescription("Runtime data range end date for the generated report.")
	private LocalDate toDate;

	@JsonPropertyDescription("Runtime filters applied to the generated report.")
	private List<SearchFilterRequest> filters;

	@JsonPropertyDescription("Optional single report format override.")
	private ReportFormatEnum reportFormat;

	@JsonPropertyDescription("Optional multiple report format override.")
	private List<ReportFormatEnum> reportFormats;

	@JsonPropertyDescription("Optional storage channel override.")
	private StorageCategoryEnum fileStorageChannel;
}
