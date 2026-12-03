package com.railcab.reports.generation.reportformats.xlsx.model;

import java.math.BigDecimal;
import java.util.Map;

import com.railcab.reports.constants.ReportsConstants;

public class SummaryStats {

    long approvedCount = ReportsConstants.ZERO_LONG;
    BigDecimal approvedAmt = ReportsConstants.BIGDECIMAL_ZERO;

    long failedCount = ReportsConstants.ZERO_LONG;
    BigDecimal failedAmt = ReportsConstants.BIGDECIMAL_ZERO;

    long totalCount = ReportsConstants.ZERO_LONG;
    BigDecimal totalAmt = ReportsConstants.BIGDECIMAL_ZERO;

    void add(Map<String, Object> row) {

        BigDecimal amt = new BigDecimal(
                String.valueOf(
                        row.getOrDefault(
                                ReportsConstants.FIELD_AMOUNT,
                                ReportsConstants.ZERO_STRING)));

        totalCount++;
        totalAmt = totalAmt.add(amt);

        String status = String.valueOf(row.get(ReportsConstants.FIELD_STATUS));
        if (ReportsConstants.STATUS_APPROVED.equalsIgnoreCase(status)) {
            approvedCount++;
            approvedAmt = approvedAmt.add(amt);
        } else {
            failedCount++;
            failedAmt = failedAmt.add(amt);
        }
    }
}
