package com.railcab.reports.setup.customfield.dto;

import java.util.List;

import com.railcab.reports.setup.customfield.model.CustomFieldConfig;

import lombok.Data;

@Data
public class CustomFieldExcelUploadResponse {

    private CustomFieldConfig savedConfig; // nullable
    private List<CustomFieldConfigData> successConfigs;
    private List<ExcelParseError> failures;

    private boolean partialSuccess;

    
}
