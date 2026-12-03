package com.railcab.config.qa;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import com.railcab.config.qa.adapter.out.jenkins.QaJenkinsHttpGateway;
import com.railcab.config.qa.config.QaJenkinsProperties;
import com.railcab.config.qa.config.QaJenkinsResilienceConfig;
import com.railcab.config.qa.domain.QaBuildRequest;
import com.railcab.config.qa.domain.QaTriggerUnavailableException;
import com.railcab.resilient.ResilientCaller;
import com.sun.net.httpserver.HttpServer;

/** The Jenkins call against a small local HTTP server: what is sent, and how every kind of failure ends. */
class QaJenkinsGatewayTest {

    private static final QaBuildRequest REQUEST = new QaBuildRequest("UI", "qa", "SMOKE", "@smoke and @wallet",
            "QA_SMOKE_OCT26_R1", "set-1", "user-9");

    private HttpServer server;
    private final AtomicReference<String> method = new AtomicReference<>();
    private final AtomicReference<String> path = new AtomicReference<>();
    private final AtomicReference<String> authorization = new AtomicReference<>();
    private final AtomicReference<String> contentType = new AtomicReference<>();
    private final AtomicReference<String> body = new AtomicReference<>();

    @AfterEach
    void stop() {
        if (server != null) {
            server.stop(0);
        }
    }

    private int start(int status, String location, long delayMs) throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            method.set(exchange.getRequestMethod());
            path.set(exchange.getRequestURI().getRawPath());
            authorization.set(exchange.getRequestHeaders().getFirst("Authorization"));
            contentType.set(exchange.getRequestHeaders().getFirst("Content-Type"));
            body.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            try {
                Thread.sleep(delayMs);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            if (location != null) {
                exchange.getResponseHeaders().add("Location", location);
            }
            exchange.sendResponseHeaders(status, -1);
            exchange.close();
        });
        server.start();
        return server.getAddress().getPort();
    }

    private static QaJenkinsHttpGateway gateway(int port, String job, Duration timeout) {
        QaJenkinsProperties props = new QaJenkinsProperties(true, "http://127.0.0.1:" + port + "/", "bot", "secret-token", job, "",
                "", timeout);
        ResilientCaller caller = new QaJenkinsResilienceConfig().qaJenkinsResilientCaller(props);
        return new QaJenkinsHttpGateway(props, caller);
    }

    @Test
    void itPostsTheBuildParametersWithBasicAuthAndReturnsTheQueueAddress() throws Exception {
        int port = start(201, "http://jenkins.example/queue/item/42/", 0);
        var answer = gateway(port, "realboom/QA/QA", Duration.ofSeconds(5)).start(REQUEST);
        assertThat(answer).contains("http://jenkins.example/queue/item/42/");
        assertThat(method.get()).isEqualTo("POST");
        assertThat(path.get()).isEqualTo("/job/realboom/job/QA/job/QA/buildWithParameters");
        assertThat(authorization.get()).isEqualTo("Basic " + Base64.getEncoder().encodeToString("bot:secret-token".getBytes(StandardCharsets.UTF_8)));
        assertThat(contentType.get()).startsWith("application/x-www-form-urlencoded");
        assertThat(body.get()).contains("TAGS=%40smoke+and+%40wallet", "TEST_ENV=qa", "RELEASE=QA_SMOKE_OCT26_R1", "SUITE=SMOKE",
                "WORKSPACE=UI", "TEST_SET_ID=set-1", "TRIGGERED_BY=user-9");
    }

    @Test
    void aMissingLocationAndMissingTestSetAreFine() throws Exception {
        int port = start(201, null, 0);
        var answer = gateway(port, "QA", Duration.ofSeconds(5)).start(new QaBuildRequest("API", "dev", "OTHER", "@a", "DEV_CUSTOM_OCT26_R1",
                null, "u"));
        assertThat(answer).isEmpty();
        assertThat(path.get()).isEqualTo("/job/QA/buildWithParameters");
        assertThat(body.get()).contains("TEST_SET_ID=");
    }

    @Test
    void aRefusalFromJenkinsIsReportedAndNotSwallowed() throws Exception {
        int port = start(403, null, 0);
        assertThatThrownBy(() -> gateway(port, "QA", Duration.ofSeconds(5)).start(REQUEST))
                .isInstanceOf(QaTriggerUnavailableException.class).hasMessageContaining("HTTP 403");
    }

    @Test
    void aServerErrorIsReportedAsUnavailableWithoutLeakingDetails() throws Exception {
        int port = start(500, null, 0);
        assertThatThrownBy(() -> gateway(port, "QA", Duration.ofSeconds(5)).start(REQUEST))
                .isInstanceOf(QaTriggerUnavailableException.class).hasMessage("Jenkins is not reachable right now; the run was not started");
    }

    @Test
    void aSlowJenkinsTimesOutAndTheCallIsNotRepeated() throws Exception {
        int[] calls = {0};
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            calls[0]++;
            try {
                Thread.sleep(1500);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            exchange.sendResponseHeaders(201, -1);
            exchange.close();
        });
        server.start();
        int port = server.getAddress().getPort();
        assertThatThrownBy(() -> gateway(port, "QA", Duration.ofMillis(300)).start(REQUEST))
                .isInstanceOf(QaTriggerUnavailableException.class);
        assertThat(calls[0]).isEqualTo(1);
    }

    @Test
    void anUnreachableJenkinsIsUnavailable() throws Exception {
        int port = start(201, null, 0);
        server.stop(0);
        assertThatThrownBy(() -> gateway(port, "QA", Duration.ofSeconds(2)).start(REQUEST))
                .isInstanceOf(QaTriggerUnavailableException.class);
    }

    @Test
    void aDisabledGatewayDoesNotStartAnything() {
        QaJenkinsProperties off = new QaJenkinsProperties(false, "", "", "", "", "", "", Duration.ofSeconds(10));
        QaJenkinsHttpGateway gateway = new QaJenkinsHttpGateway(off, new QaJenkinsResilienceConfig().qaJenkinsResilientCaller(off));
        assertThat(gateway.enabled()).isFalse();
        assertThatThrownBy(() -> gateway.start(REQUEST)).isInstanceOf(QaTriggerUnavailableException.class);
    }

    // ---- properties ----

    @Test
    void theSettingsOfAnEnabledGatewayAreRequired() {
        assertThat(new QaJenkinsProperties(false, "", "", "", "", "", "", null).enabled()).isFalse();
        for (QaJenkinsPropertiesCase bad : new QaJenkinsPropertiesCase[] {
                new QaJenkinsPropertiesCase("", "u", "t", "j", "base-url"),
                new QaJenkinsPropertiesCase("http://j", " ", "t", "j", "user"),
                new QaJenkinsPropertiesCase("http://j", "u", "", "j", "token"),
                new QaJenkinsPropertiesCase("http://j", "u", "t", "", "job")}) {
            assertThatThrownBy(() -> new QaJenkinsProperties(true, bad.baseUrl, bad.user, bad.token, bad.job, "", "", Duration.ofSeconds(5)))
                    .isInstanceOf(IllegalStateException.class).hasMessageContaining(bad.name);
        }
        assertThatThrownBy(() -> new QaJenkinsProperties(true, "http://j", "u", "t", "j", "", "", Duration.ZERO))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("timeout");
    }

    @Test
    void aWorkspaceCanHaveItsOwnJob() {
        QaJenkinsProperties shared = new QaJenkinsProperties(true, "http://j", "u", "t", "all", "", "", Duration.ofSeconds(5));
        assertThat(shared.jobFor("UI")).isEqualTo("all");
        assertThat(shared.jobFor("API")).isEqualTo("all");
        QaJenkinsProperties split = new QaJenkinsProperties(true, "http://j", "u", "t", "", "ui-job", "api-job", Duration.ofSeconds(5));
        assertThat(split.jobFor("UI")).isEqualTo("ui-job");
        assertThat(split.jobFor("API")).isEqualTo("api-job");
        QaJenkinsProperties mixed = new QaJenkinsProperties(true, "http://j", "u", "t", "all", "ui-job", "", Duration.ofSeconds(5));
        assertThat(mixed.jobFor("API")).isEqualTo("all");
        assertThat(mixed.jobFor("UI")).isEqualTo("ui-job");
        assertThatThrownBy(() -> new QaJenkinsProperties(true, "http://j", "u", "t", "", "ui-job", "", Duration.ofSeconds(5)))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void aVeryShortTimeoutIsRaisedToAWorkableMinimum() {
        QaJenkinsProperties tiny = new QaJenkinsProperties(true, "http://j", "u", "t", "j", "", "", Duration.ofMillis(1));
        assertThat(new QaJenkinsResilienceConfig().qaJenkinsResilientCaller(tiny).name()).isEqualTo("qa-jenkins");
    }

    private record QaJenkinsPropertiesCase(String baseUrl, String user, String token, String job, String name) {
    }
}
