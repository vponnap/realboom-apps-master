package com.rider.driverearningsservice.shared.concurrent;

import com.rider.driverearningsservice.shared.exception.UpstreamServiceException;
import org.slf4j.MDC;

import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Future;

/**
 * Runs independent downstream calls of one request side by side on virtual threads.
 *
 * <p>The outbound WebClient filters ({@code CorrelationIdPropagation}, {@code TenantIdPropagation}) read the correlation
 * id and the session's organization from the calling thread's MDC, which a new thread does not inherit. {@link #inRequestContext}
 * copies the caller's MDC onto the worker thread for the duration of the call, so each call still carries
 * {@code X-Correlation-ID} and {@code X-Tenant-Id}. The Authorization header is passed to the clients explicitly by the
 * caller, so it needs no copying.
 */
public final class ParallelCalls {

    private ParallelCalls() {
    }

    /**
     * Wraps a call so it runs with the MDC of the thread that wraps it (the request thread).
     *
     * @param call the downstream call
     * @return a callable for an executor
     */
    public static <T> Callable<T> inRequestContext(Callable<T> call) {
        Map<String, String> context = MDC.getCopyOfContextMap();
        return () -> {
            Map<String, String> previous = MDC.getCopyOfContextMap();
            if (context == null) {
                MDC.clear();
            } else {
                MDC.setContextMap(context);
            }
            try {
                return call.call();
            } finally {
                if (previous == null) {
                    MDC.clear();
                } else {
                    MDC.setContextMap(previous);
                }
            }
        };
    }

    /**
     * Waits for a call and returns its result. A failed call rethrows its own exception unchanged (so callers see the
     * same {@code UpstreamServiceException} / {@code DownstreamUnavailableException} as a sequential call would throw).
     *
     * @param future the submitted call
     * @return its result
     */
    public static <T> T join(Future<T> future) {
        try {
            return future.get();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new UpstreamServiceException("Interrupted while waiting for a downstream service.");
        } catch (ExecutionException e) {
            Throwable cause = e.getCause();
            if (cause instanceof RuntimeException runtime) {
                throw runtime;
            }
            if (cause instanceof Error error) {
                throw error;
            }
            throw new UpstreamServiceException("A downstream call failed: " + cause);
        }
    }
}
