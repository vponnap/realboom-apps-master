package com.railcab.reports.notification.email.mailgun;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.Executor;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import com.railcab.reports.configuration.database.ConnectionPoolManager;
import com.railcab.reports.notification.model.MailConfig;
import com.sun.net.httpserver.HttpServer;

class EmailGunServiceImplTest {

    private static final Executor DIRECT = Runnable::run;

    private HttpServer server;
    private final AtomicInteger status = new AtomicInteger(200);
    private final AtomicReference<String> received = new AtomicReference<>();
    private final AtomicReference<String> authorization = new AtomicReference<>();
    private EmailGunServiceImpl service;
    private MailConfig config;

    @BeforeEach
    void setUp() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/messages", exchange -> {
            received.set(new String(exchange.getRequestBody().readAllBytes()));
            authorization.set(exchange.getRequestHeaders().getFirst("Authorization"));
            byte[] body = "{\"message\":\"queued\"}".getBytes();
            exchange.sendResponseHeaders(status.get(), body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        server.start();
        service = new EmailGunServiceImpl(new ConnectionPoolManager());
        config = new MailConfig();
        config.setUrl("http://127.0.0.1:" + server.getAddress().getPort() + "/messages");
        config.setUsername("api");
        config.setPassword("key");
        config.setFromEmail("from@example.com");
    }

    @AfterEach
    void tearDown() {
        server.stop(0);
    }

    private CompletableFuture<Void> send(CompletableFuture<byte[]> file, String html) {
        return service.sendEmailWithByteAttachmentAsync("RIDES", List.of("to@example.com"), List.of("cc@example.com"),
                "Daily report", "report.csv", file, config, DIRECT, html);
    }

    @Test
    void reportsAreSentAsAttachmentsWithHtmlAndTextBodies() {
        send(CompletableFuture.completedFuture("a,b".getBytes()), "<p>hi</p>").join();

        assertThat(received.get()).contains("to@example.com").contains("cc@example.com").contains("Daily report")
                .contains("from@example.com").contains("<p>hi</p>").contains("report.csv").contains("a,b");
        assertThat(authorization.get()).startsWith("Basic ");
    }

    @Test
    void emptyAttachmentsAndBlankHtmlAreOmitted() {
        send(CompletableFuture.completedFuture(new byte[0]), " ").join();
        assertThat(received.get()).doesNotContain("report.csv").doesNotContain("name=\"html\"");

        send(CompletableFuture.completedFuture(null), null).join();
        assertThat(received.get()).doesNotContain("report.csv");
    }

    @Test
    void mailWithoutAFileFutureIsSentAsPlainText() {
        send(null, null).join();

        assertThat(received.get()).contains("to%40example.com").contains("text=").doesNotContain("report.csv");
    }

    @Test
    void nonSuccessResponsesFailTheFuture() {
        status.set(500);

        assertThatThrownBy(() -> send(CompletableFuture.completedFuture(new byte[] { 1 }), null).join())
                .isInstanceOf(CompletionException.class);
        assertThatThrownBy(() -> send(null, null).join()).isInstanceOf(CompletionException.class);
    }

    @Test
    void theProductNameIsRequired() {
        assertThatThrownBy(() -> service.sendEmailWithByteAttachmentAsync(null, List.of(), List.of(), "s", "f",
                CompletableFuture.completedFuture(new byte[0]), config, DIRECT, null))
                .isInstanceOf(NullPointerException.class);
    }

    @Test
    void nullRecipientListsAreSentAsEmpty() {
        service.sendEmailWithByteAttachmentAsync("RIDES2", null, null, null, "f", null, config, DIRECT, null).join();

        assertThat(received.get()).isNotNull();
    }

    @Test
    void theResilienceFallbackWrapsTheCause() {
        CompletableFuture<Void> failed = ReflectionTestUtils.invokeMethod(service,
                "sendEmailWithByteAttachmentAsyncFallback", "P", List.of(), List.of(), "s", "a.csv", null, config, DIRECT,
                "b", new IllegalStateException("open"));

        assertThatThrownBy(failed::join).hasMessageContaining("a.csv").hasRootCauseInstanceOf(IllegalStateException.class);
    }
}
