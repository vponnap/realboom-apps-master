package com.railcab.reports.setup.stats.dto;

import lombok.AllArgsConstructor;

import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@AllArgsConstructor
@NoArgsConstructor
public class ActiveProductResponse {
	private String productName;
	private String deliveryChannel;
	private long total;
	private double successRate;

}

