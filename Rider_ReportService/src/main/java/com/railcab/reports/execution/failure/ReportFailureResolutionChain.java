package com.railcab.reports.execution.failure;

import org.springframework.stereotype.Component;

import java.util.List;

@Component
public class ReportFailureResolutionChain {

    private final List<ReportFailureResolver> resolvers;

    public ReportFailureResolutionChain(List<ReportFailureResolver> resolvers) {
        this.resolvers = resolvers;
    }

    public ReportFailureMapping resolve(Throwable error, String fallbackMessage, String fallbackCode) {
        Throwable root = unwrap(error);
        for (ReportFailureResolver resolver : resolvers) {
            if (resolver.supports(root)) {
                return resolver.resolve(root, fallbackMessage, fallbackCode);
            }
        }
        return new ReportFailureMapping(fallbackMessage, fallbackCode);
    }

    private Throwable unwrap(Throwable error) {
        if (error == null) {
            return null;
        }
        Throwable root = error;
        if (error instanceof java.util.concurrent.CompletionException completionException
                && completionException.getCause() != null) {
            root = completionException.getCause();
        }
        return root;
    }
}
