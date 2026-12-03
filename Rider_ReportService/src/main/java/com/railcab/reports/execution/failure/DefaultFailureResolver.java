package com.railcab.reports.execution.failure;

import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

@Component
@Order(1000)
public class DefaultFailureResolver implements ReportFailureResolver {

    @Override
    public boolean supports(Throwable root) {
        return true;
    }

    @Override
    public ReportFailureMapping resolve(Throwable root, String fallbackMessage, String fallbackCode) {
        return new ReportFailureMapping(fallbackMessage, fallbackCode);
    }
}
