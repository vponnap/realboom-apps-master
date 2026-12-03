package com.railcab.reports.setup.customfield.dto;

import java.util.List;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode
public class CustomFieldConfigData {
	private String sourceCollection;
	private List<FieldMeta> fields;
	private Boolean active = true;
}
