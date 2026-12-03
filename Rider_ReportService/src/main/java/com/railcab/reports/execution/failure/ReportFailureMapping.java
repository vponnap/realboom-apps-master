package com.railcab.reports.execution.failure;

public record ReportFailureMapping(String userMessage, String userCode, boolean retryable) {

    public ReportFailureMapping(String userMessage, String userCode) {
        this(userMessage, userCode, false);
    }
}
