package com.railcab.reports.execution.failure;

public interface ReportFailureResolver {

    boolean supports(Throwable root);

    ReportFailureMapping resolve(Throwable root, String fallbackMessage, String fallbackCode);
}
