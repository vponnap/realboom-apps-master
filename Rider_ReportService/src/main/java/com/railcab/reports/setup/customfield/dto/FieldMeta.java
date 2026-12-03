package com.railcab.reports.setup.customfield.dto;

import com.railcab.reports.constants.EnumHelper.FieldDataType;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode(callSuper = false)
public class FieldMeta {
	private String fieldName;
	private String headerName;
	private FieldDataType dataType;
	private Boolean sensitive = false;
	private Boolean amountGroup = false;
	private Boolean dateGroup = false;
}
