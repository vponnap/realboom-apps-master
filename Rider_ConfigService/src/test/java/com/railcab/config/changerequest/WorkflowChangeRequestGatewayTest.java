package com.railcab.config.changerequest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.http.HttpStatus;
import org.springframework.web.reactive.function.client.WebClient;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.railcab.config.changerequest.ChangeRequestGateway.Submission;
import com.railcab.config.common.ConfigException;
import com.railcab.config.config.ConfigServiceProperties;
import com.railcab.resilient.CorrelationIdPropagation;
import com.railcab.resilient.ResilienceProfile;
import com.railcab.resilient.ResilientCaller;
import com.sun.net.httpserver.HttpServer;

/** Plain unit test: a JDK HttpServer stands in for Rider_WorkflowService. */
class WorkflowChangeRequestGatewayTest {

    private HttpServer server;
    private final AtomicInteger hits = new AtomicInteger();
    private volatile int status = 201;
    private volatile String seenCorrelationId;
    private volatile String body = "{\"object\":{\"request\":{\"id\":\"cr-1\",\"status\":\"PENDING\"}}}";

    @BeforeEach
    void start() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/api/v1/workflow/change-requests", ex -> {
            hits.incrementAndGet();
            seenCorrelationId = ex.getRequestHeaders().getFirst(CorrelationIdPropagation.HEADER);
            ex.getRequestBody().readAllBytes();
            byte[] out = body.getBytes(StandardCharsets.UTF_8);
            ex.getResponseHeaders().add("Content-Type", "application/json");
            ex.sendResponseHeaders(status, out.length);
            ex.getResponseBody().write(out);
            ex.close();
        });
        server.start();
    }

    @AfterEach
    void stop() {
        server.stop(0);
    }

    private WorkflowChangeRequestGateway gateway(String baseUrl, int breakerMinCalls) {
        ConfigServiceProperties props = new ConfigServiceProperties();
        props.getWorkflow().setBaseUrl(baseUrl);
        ResilientCaller caller = new ResilientCaller("workflow-test", ResilienceProfile.defaults()
                .withCallTimeout(Duration.ofSeconds(2))
                .withBreaker(10, breakerMinCalls, 50f, Duration.ofSeconds(30)));
        // The real application adds this filter to the WebClient (WebClientConfig); it must work on Spring Framework 7.
        return new WorkflowChangeRequestGateway(WebClient.builder().filter(CorrelationIdPropagation.filter()), props,
                new ObjectMapper(), caller);
    }

    private String url() {
        return "http://127.0.0.1:" + server.getAddress().getPort();
    }

    private static Submission submission() {
        return new Submission("CONFIG", "k", "title", null, Map.of(), Map.of("v", 1), "http://cb", null);
    }

    /**
     * Regression: the shared library was compiled against Spring Framework 6 and called HttpHeaders.containsKey(Object),
     * which Framework 7 removed, so every call made while a correlation id was set (i.e. every real request) failed
     * with a NoSuchMethodError and the service answered 500. Without an id the filter returns early, so the other
     * tests never reached that line.
     */
    @Test
    void forwardsTheCorrelationIdWhenOneIsSet() {
        MDC.put(CorrelationIdPropagation.MDC_KEY, "corr-42");
        try {
            var result = gateway(url(), 5).submit(submission(), "tok");
            assertThat(result.id()).isEqualTo("cr-1");
            assertThat(seenCorrelationId).isEqualTo("corr-42");
        } finally {
            MDC.remove(CorrelationIdPropagation.MDC_KEY);
        }
    }

    @Test
    void successfulSubmitReturnsTheCreatedRequest() {
        var result = gateway(url(), 5).submit(submission(), "tok");
        assertThat(result.id()).isEqualTo("cr-1");
        assertThat(hits.get()).isEqualTo(1);
    }

    @Test
    void aRejectionFromWorkflowKeepsItsMeaningAndIsNotRetried() {
        status = 403;
        body = "{}";
        assertThatThrownBy(() -> gateway(url(), 5).submit(submission(), "tok"))
                .isInstanceOfSatisfying(ConfigException.class, e -> assertThat(e.getStatus()).isEqualTo(HttpStatus.FORBIDDEN));
        status = 422;
        assertThatThrownBy(() -> gateway(url(), 5).submit(submission(), "tok"))
                .isInstanceOfSatisfying(ConfigException.class, e -> assertThat(e.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST));
        assertThat(hits.get()).isEqualTo(2);
    }

    @Test
    void aServerErrorIsA503AndTheSubmitIsNeverRetried() {
        status = 503;
        body = "{}";
        assertThatThrownBy(() -> gateway(url(), 5).submit(submission(), "tok"))
                .isInstanceOfSatisfying(ConfigException.class, e -> {
                    assertThat(e.getStatus()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
                    assertThat(e.getMessage()).contains("Nothing was changed");
                });
        assertThat(hits.get()).isEqualTo(1);
    }

    @Test
    void anUnreachableWorkflowIsA503() {
        String dead = url();
        server.stop(0);
        assertThatThrownBy(() -> gateway(dead, 5).submit(submission(), "tok"))
                .isInstanceOfSatisfying(ConfigException.class, e -> {
                    assertThat(e.getStatus()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
                    assertThat(e.getMessage()).contains("Nothing was changed");
                });
    }

    @Test
    void anOpenBreakerAnswers503WithoutCallingWorkflow() {
        status = 500;
        body = "{}";
        WorkflowChangeRequestGateway g = gateway(url(), 2);
        for (int i = 0; i < 2; i++) {
            assertThatThrownBy(() -> g.submit(submission(), "tok")).isInstanceOf(ConfigException.class);
        }
        int before = hits.get();
        assertThatThrownBy(() -> g.submit(submission(), "tok"))
                .isInstanceOfSatisfying(ConfigException.class, e -> {
                    assertThat(e.getStatus()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
                    assertThat(e.getMessage()).contains("temporarily unavailable");
                });
        assertThat(hits.get()).isEqualTo(before);
    }
}
