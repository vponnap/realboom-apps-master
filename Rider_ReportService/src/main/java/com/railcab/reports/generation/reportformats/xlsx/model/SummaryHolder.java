package com.railcab.reports.generation.reportformats.xlsx.model;

import java.math.BigDecimal;

public class SummaryHolder {
    public long approvedCount;
    public long totalCount;
    public BigDecimal approvedAmount = BigDecimal.ZERO;
    public BigDecimal totalAmount = BigDecimal.ZERO;

    public void addTotal(BigDecimal amt) {
        totalCount++;
        totalAmount = totalAmount.add(amt);
    }

    public void addApproved(BigDecimal amt) {
        approvedCount++;
        approvedAmount = approvedAmount.add(amt);
    }
}
