package com.railcab.reports.generation.reportformats.xlsx.model;

public record SummaryKey(
        String network,
        String deviceChannel,
        String acquiringType,
        String settlementType,
        String txnType
) {}
