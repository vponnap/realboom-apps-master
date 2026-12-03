package com.railcab.reports.setup.customfield.dto;

import java.util.ArrayList;
import java.util.List;

import lombok.Data;

@Data
public class ExcelParseResult {

	private List<CustomFieldConfigData> successConfigs = new ArrayList<>();
	private List<ExcelParseError> failures = new ArrayList<>();
}
