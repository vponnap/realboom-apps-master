package com.railcab.reports.setup.reportsconfig.dto;

import lombok.Data;

@Data
public class DeleteReportSpecRequest {

	private String productName;
	
	private String reportCode;
}
