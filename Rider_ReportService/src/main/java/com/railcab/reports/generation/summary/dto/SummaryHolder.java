package com.railcab.reports.generation.summary.dto;

import java.math.BigDecimal;

import lombok.Data;

@Data
public class SummaryHolder {
	public long count = 0;
	public BigDecimal amount = BigDecimal.ZERO;
	public long approvedCount = 0;
	public BigDecimal approvedAmount = BigDecimal.ZERO;
	public long totalCount = 0;
	public BigDecimal totalAmount = BigDecimal.ZERO;
	public void addApproved(BigDecimal amt) {
		approvedCount++;
		approvedAmount = approvedAmount.add(amt);
	}

	public void addTotal(BigDecimal amt) {
		totalCount++;
		totalAmount = totalAmount.add(amt);
	}
}
