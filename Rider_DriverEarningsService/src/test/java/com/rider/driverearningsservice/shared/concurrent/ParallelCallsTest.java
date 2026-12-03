package com.rider.driverearningsservice.shared.concurrent;

import com.rider.driverearningsservice.shared.exception.UpstreamServiceException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;

import java.io.IOException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Callable;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ParallelCallsTest {

    @AfterEach
    void clear() {
        MDC.clear();
    }

    @Test
    void theCallRunsWithTheWrappingThreadsMdcAndTheWorkerMdcIsRestoredAfterwards() throws Exception {
        MDC.put("correlationId", "c-1");
        Callable<String> call = ParallelCalls.inRequestContext(() -> MDC.get("correlationId"));
        MDC.clear();
        MDC.put("correlationId", "worker-own");

        assertThat(call.call()).isEqualTo("c-1");
        assertThat(MDC.get("correlationId")).isEqualTo("worker-own");
    }

    @Test
    void aCallerWithoutMdcRunsTheCallWithAnEmptyMdc() throws Exception {
        Callable<String> call = ParallelCalls.inRequestContext(() -> MDC.get("tenantId"));
        MDC.put("tenantId", "leftover");

        assertThat(call.call()).isNull();
        assertThat(MDC.get("tenantId")).isEqualTo("leftover");
    }

    @Test
    void joinReturnsTheResultAndRethrowsRuntimeFailuresUnchanged() {
        assertThat(ParallelCalls.join(CompletableFuture.completedFuture(7))).isEqualTo(7);
        assertThatThrownBy(() -> ParallelCalls.join(CompletableFuture.failedFuture(new UpstreamServiceException("down"))))
                .isInstanceOf(UpstreamServiceException.class).hasMessage("down");
    }

    @Test
    void joinWrapsACheckedFailure() {
        assertThatThrownBy(() -> ParallelCalls.join(CompletableFuture.failedFuture(new IOException("io"))))
                .isInstanceOf(UpstreamServiceException.class);
    }

    @Test
    void joinWhenInterruptedKeepsTheInterruptFlag() {
        Thread.currentThread().interrupt();
        try {
            assertThatThrownBy(() -> ParallelCalls.join(new CompletableFuture<Integer>()))
                    .isInstanceOf(UpstreamServiceException.class);
            assertThat(Thread.currentThread().isInterrupted()).isTrue();
        } finally {
            Thread.interrupted();
        }
    }
}
