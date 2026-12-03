package com.railcab.reports.generation.manual.queue;

public record MerchantReportQueueResult(String batchId, int totalMerchants, int queuedMerchants, String status) {
}
