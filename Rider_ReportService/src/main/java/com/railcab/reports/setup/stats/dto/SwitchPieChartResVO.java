package com.railcab.reports.setup.stats.dto;

import java.util.List;

import lombok.Data;

@Data
public class SwitchPieChartResVO {

	private List<String> labels;
	
	private Object data;
}

