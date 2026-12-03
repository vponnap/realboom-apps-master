package com.railcab.wallet.adapter.out.workflow;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.railcab.resilient.ResilienceProfile;
import com.railcab.resilient.ResilientCaller;
import com.railcab.wallet.domain.WalletDomainException;
import com.railcab.wallet.domain.WalletErrorCode;
import com.railcab.wallet.domain.port.ApprovalWorkflow;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The approval client against a loopback stub of Rider_WorkflowService: the answer is read, a refusal never looks like
 * success, and an outage ends as DOWNSTREAM_UNAVAILABLE with nothing assumed to be sent.
 */
class WorkflowChangeRequestClientTest {

    private HttpServer server;
    private int status;
    private String responseBody;
    private final AtomicReference<String> authorization = new AtomicReference<>();
    private final AtomicReference<String> requestBody = new AtomicReference<>();
    private final AtomicReference<String> path = new AtomicReference<>();

    @BeforeEach
    void start() throws IOException {
        server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.createContext("/", exchange -> {
            authorization.set(exchange.getRequestHeaders().getFirst("Authorization"));
            path.set(exchange.getRequestURI().getPath());
            requestBody.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            byte[] out = responseBody.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(status, out.length == 0 ? -1 : out.length);
            if (out.length > 0) {
                exchange.getResponseBody().write(out);
            }
            exchange.close();
        });
        server.start();
    }

    @AfterEach
    void stop() {
        server.stop(0);
    }

    private WorkflowChangeRequestClient client(String baseUrl) {
        ResilientCaller caller = new ResilientCaller("wf-test", ResilienceProfile.defaults()
                .withCallTimeout(Duration.ofSeconds(5)).withMaxAttempts(1));
        return new WorkflowChangeRequestClient(new ObjectMapper(), caller, baseUrl);
    }

    private WorkflowChangeRequestClient client() {
        return client("http://127.0.0.1:" + server.getAddress().getPort() + "//");
    }

    private static ApprovalWorkflow.Submission submission() {
        return new ApprovalWorkflow.Submission("WALLET_ADJUSTMENT", "subj-1", "Title", "Summary",
                Map.of("a", 1), Map.of("a", 2), "http://cb", "flow");
    }

    @Test
    void submitsAsTheCallerAndReadsTheNestedRequest() {
        status = 200;
        responseBody = "{\"object\":{\"request\":{\"id\":\"cr-1\",\"status\":\"IN_REVIEW\"}}}";
        ApprovalWorkflow.Submitted result = client().submit(submission(), "tok");
        assertThat(result.changeRequestId()).isEqualTo("cr-1");
        assertThat(result.status()).isEqualTo("IN_REVIEW");
        assertThat(authorization.get()).isEqualTo("Bearer tok");
        assertThat(path.get()).isEqualTo("/api/v1/workflow/change-requests");
        assertThat(requestBody.get()).contains("\"subjectId\":\"subj-1\"").contains("\"flowKey\":\"flow\"");
    }

    @Test
    void aFlatAnswerWithoutStatusDefaultsToPending() {
        status = 200;
        responseBody = "{\"object\":{\"id\":\"cr-2\"}}";
        ApprovalWorkflow.Submitted result = client().submit(submission(), "tok");
        assertThat(result.changeRequestId()).isEqualTo("cr-2");
        assertThat(result.status()).isEqualTo("PENDING");
    }

    @Test
    void anAnswerWithoutAnIdIsNeverTreatedAsSent() {
        status = 200;
        responseBody = "{\"object\":{}}";
        assertThatThrownBy(() -> client().submit(submission(), "tok")).isInstanceOf(WalletDomainException.class)
                .satisfies(e -> assertThat(((WalletDomainException) e).errorCode())
                        .isEqualTo(WalletErrorCode.DOWNSTREAM_UNAVAILABLE))
                .hasMessageContaining("no request id");
    }

    @Test
    void anUnreadableAnswerIsDownstreamUnavailable() {
        status = 200;
        responseBody = "<html>";
        assertThatThrownBy(() -> client().submit(submission(), "tok")).isInstanceOf(WalletDomainException.class)
                .hasMessageContaining("could not be read");
    }

    @Test
    void anEmptyAnswerIsDownstreamUnavailable() {
        status = 200;
        responseBody = "";
        assertThatThrownBy(() -> client().submit(submission(), "tok")).isInstanceOf(WalletDomainException.class)
                .satisfies(e -> assertThat(((WalletDomainException) e).errorCode())
                        .isEqualTo(WalletErrorCode.DOWNSTREAM_UNAVAILABLE));
    }

    @Test
    void authAndValidationRefusalsMapToForbiddenAndValidationError() {
        responseBody = "{}";
        for (int s : new int[]{401, 403}) {
            status = s;
            assertThatThrownBy(() -> client().submit(submission(), "tok"))
                    .satisfies(e -> assertThat(((WalletDomainException) e).errorCode()).isEqualTo(WalletErrorCode.FORBIDDEN))
                    .hasMessageContaining("HTTP " + s);
        }
        status = 422;
        assertThatThrownBy(() -> client().submit(submission(), "tok"))
                .satisfies(e -> assertThat(((WalletDomainException) e).errorCode())
                        .isEqualTo(WalletErrorCode.VALIDATION_ERROR));
    }

    @Test
    void aServerErrorIsAnOutageAndIsNotRetried() {
        status = 503;
        responseBody = "{}";
        assertThatThrownBy(() -> client().submit(submission(), "tok"))
                .satisfies(e -> assertThat(((WalletDomainException) e).errorCode())
                        .isEqualTo(WalletErrorCode.DOWNSTREAM_UNAVAILABLE))
                .hasMessageContaining("Nothing was sent");
    }

    @Test
    void aClosedPortIsAnOutage() {
        int port = server.getAddress().getPort();
        server.stop(0);
        assertThatThrownBy(() -> client("http://127.0.0.1:" + port).submit(submission(), "tok"))
                .satisfies(e -> assertThat(((WalletDomainException) e).errorCode())
                        .isEqualTo(WalletErrorCode.DOWNSTREAM_UNAVAILABLE));
    }
}
