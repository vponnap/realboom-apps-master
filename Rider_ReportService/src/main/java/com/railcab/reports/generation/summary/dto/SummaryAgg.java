package com.railcab.reports.generation.summary.dto;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.Map;

public class SummaryAgg {
    long totalCount = 0;
    BigDecimal totalAmount = BigDecimal.ZERO;

    Map<String, Long> countByNetwork = new HashMap<>();
    Map<String, BigDecimal> amountByNetwork = new HashMap<>();
}
