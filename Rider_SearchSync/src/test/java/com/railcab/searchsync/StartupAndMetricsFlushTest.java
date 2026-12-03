package com.railcab.searchsync;

import static org.assertj.core.api.Assertions.assertThat;

import com.railcab.searchsync.domain.metrics.SyncMetrics;
import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.Test;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.WebApplicationType;
import org.springframework.context.ConfigurableApplicationContext;

/**
 * The process contract: no web server, the exit code is the run result, and closing the context (which
 * {@code SpringApplication.exit} does before the JVM stops) pushes the final OTLP metrics even though the export step is
 * far longer than the run. Runs on the H2 metadata store of the dev profile, so it also proves the schema scripts on H2.
 */
class StartupAndMetricsFlushTest {

    private static ConfigurableApplicationContext start(String collector, String... args) {
        SpringApplication application = new SpringApplication(SearchSyncApplication.class);
        application.setWebApplicationType(WebApplicationType.NONE);
        application.setAdditionalProfiles("dev");
        // command-line style arguments win over application.properties, so the step and the collector are really ours
        List<String> all = new java.util.ArrayList<>(List.of(
                "--spring.datasource.url=jdbc:h2:mem:flush" + System.nanoTime() + ";MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
                "--management.otlp.metrics.export.enabled=true",
                "--management.otlp.metrics.export.url=" + collector,
                "--management.otlp.metrics.export.step=1h"));
        all.addAll(List.of(args));
        return application.run(all.toArray(String[]::new));
    }

    @Test
    void theFinalMetricsAreFlushedWhenTheContextIsClosedAndNotBefore() throws Exception {
        List<String> bodies = new CopyOnWriteArrayList<>();
        HttpServer collector = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        collector.createContext("/v1/metrics", exchange -> {
            bodies.add(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.ISO_8859_1));
            exchange.sendResponseHeaders(200, -1);
            exchange.close();
        });
        collector.start();
        try {
            ConfigurableApplicationContext context = start("http://127.0.0.1:" + collector.getAddress().getPort() + "/v1/metrics",
                    "--list-jobs");
            context.getBean(SyncMetrics.class).runFinished("flush-job", "USER", "success", Duration.ofSeconds(2));
            context.getBean(SyncMetrics.class).recordsWritten("flush-job", "USER", 42);
            assertThat(bodies).as("the step is one hour: nothing is pushed while running").isEmpty();
            int exit = SpringApplication.exit(context);
            assertThat(exit).isZero();
            assertThat(bodies).as("closing the context pushed the last interval").isNotEmpty();
            String all = String.join("", bodies);
            assertThat(all).contains("searchsync.run.result").contains("searchsync.records.written").contains("realboom-search-sync");
        } finally {
            collector.stop(0);
        }
    }

    @Test
    void anUnreachableCollectorDoesNotHangOrChangeTheExitCode() {
        long started = System.nanoTime();
        ConfigurableApplicationContext context = start("http://127.0.0.1:1/v1/metrics", "--list-jobs");
        context.getBean(SyncMetrics.class).recordsWritten("j", "USER", 1);
        assertThat(SpringApplication.exit(context)).isZero();
        assertThat(Duration.ofNanos(System.nanoTime() - started)).isLessThan(Duration.ofSeconds(30));
    }

    @Test
    void launchWithoutArgumentsExitsWithTheInvalidCode() {
        ConfigurableApplicationContext context = start("http://127.0.0.1:1/v1/metrics");
        assertThat(SpringApplication.exit(context)).isEqualTo(2);
    }

    @Test
    void thereIsNoWebServerAndNoWebStackOnTheClassPath() {
        ConfigurableApplicationContext context = start("http://127.0.0.1:1/v1/metrics", "--list-jobs");
        assertThat(context.getClass().getSimpleName()).doesNotContain("Web");
        assertThat(org.springframework.util.ClassUtils.isPresent("org.springframework.web.servlet.DispatcherServlet", null)).isFalse();
        assertThat(org.springframework.util.ClassUtils.isPresent("org.apache.catalina.startup.Tomcat", null)).isFalse();
        SpringApplication.exit(context);
    }
}
