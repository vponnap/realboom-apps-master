package com.railcab.reports.setup.importconfig.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class BulkImportError {
	private String sheetName;
	private Integer rowNumber;
	private String reference;
	private String message;
}
