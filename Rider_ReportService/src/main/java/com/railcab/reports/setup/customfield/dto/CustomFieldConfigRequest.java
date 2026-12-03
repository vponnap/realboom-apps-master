package com.railcab.reports.setup.customfield.dto;

import java.util.List;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class CustomFieldConfigRequest {
	private String productName;
	private List<CustomFieldConfigData> customFieldConfigData;
    private Integer version;
    private Boolean isLatest;
}
