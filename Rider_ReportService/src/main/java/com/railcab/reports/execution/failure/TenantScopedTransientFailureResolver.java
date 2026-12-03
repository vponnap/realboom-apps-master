package com.railcab.reports.execution.failure;

import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

@Component
@Order(45)
public class TenantScopedTransientFailureResolver implements ReportFailureResolver {

    @Override
    public boolean supports(Throwable root) {
        if (root == null || root.getMessage() == null) {
            return false;
        }
        String message = root.getMessage().toLowerCase();
        return message.contains("tenant")
                && (message.contains("timeout")
                || message.contains("temporarily unavailable")
                || message.contains("throttl")
                || message.contains("too many requests"));
    }

    @Override
    public ReportFailureMapping resolve(Throwable root, String fallbackMessage, String fallbackCode) {
        return new ReportFailureMapping(fallbackMessage, fallbackCode, true);
    }
}
