package com.railcab.reports.setup.importconfig.dto;

import java.util.ArrayList;
import java.util.List;

import lombok.Data;

@Data
public class BulkImportResult {
	private boolean success;
	private String productName;
	private Object systemConfiguration;
	private Object customFieldConfiguration;
	private Object reportsConfiguration;
	private int customFieldCollectionCount;
	private int reportCount;
	private List<BulkImportError> errors = new ArrayList<>();

	public void addError(String sheetName, Integer rowNumber, String reference, String message) {
		errors.add(new BulkImportError(sheetName, rowNumber, reference, message));
	}
}
