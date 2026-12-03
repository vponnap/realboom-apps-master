package com.railcab.reports.datasources.dremio.catalog;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.sun.net.httpserver.HttpServer;

class DremioCatalogClientTest {

    private HttpServer server;
    private final Map<String, String> responses = new ConcurrentHashMap<>();
    private final AtomicReference<String> authorization = new AtomicReference<>();
    private final DremioCatalogClient client = new DremioCatalogClient();
    private String baseUrl;

    @BeforeEach
    void setUp() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            authorization.set(exchange.getRequestHeaders().getFirst("Authorization"));
            String body = responses.get(exchange.getRequestURI().getPath());
            if (body == null) {
                exchange.sendResponseHeaders(404, -1);
            } else {
                byte[] bytes = body.getBytes();
                exchange.getResponseHeaders().add("Content-Type", "application/json");
                exchange.sendResponseHeaders(200, bytes.length);
                exchange.getResponseBody().write(bytes);
            }
            exchange.close();
        });
        server.start();
        baseUrl = "http://127.0.0.1:" + server.getAddress().getPort();
    }

    @AfterEach
    void tearDown() {
        server.stop(0);
    }

    @Test
    void foldersAndDatasetsAreListedByTheirLastPathSegment() {
        responses.put("/api/v3/catalog/by-path/cat/src", "{\"children\":["
                + "{\"type\":\"CONTAINER\",\"containerType\":\"FOLDER\",\"path\":[\"src\",\"folderA\"]},"
                + "{\"type\":\"DATASET\",\"path\":[\"src\",\"dataset1\"]},"
                + "{\"type\":\"CONTAINER\",\"containerType\":\"SOURCE\",\"path\":[\"src\",\"skipped\"]},"
                + "{\"type\":\"DATASET\",\"path\":[]},"
                + "{\"type\":\"DATASET\"},"
                + "{\"type\":\"DATASET\",\"path\":[\"src\",null]}]}");

        assertThat(client.getFolders(baseUrl, "tok", "cat", "src")).containsExactly("folderA", "dataset1");
        assertThat(authorization.get()).isEqualTo("Bearer tok");
    }

    @Test
    void responsesWithoutChildrenYieldNoFolders() {
        responses.put("/api/v3/catalog/by-path/cat/none", "{\"other\":1}");
        responses.put("/api/v3/catalog/by-path/cat/null", "null");

        assertThat(client.getFolders(baseUrl, "tok", "cat", "none")).isEmpty();
        assertThat(client.getFolders(baseUrl, "tok", "cat", "null")).isEmpty();
    }

    @Test
    void physicalDatasetColumnsAreNormalised() {
        responses.put("/api/v3/catalog/by-path/cat/src/ds", "{\"id\":\"abc\",\"fields\":["
                + "{\"name\":\"first__name\"},{\"name\":\"amount\"},{\"type\":\"noname\"}]}");

        assertThat(client.fetchDatasetColumnsWithoutQuery(baseUrl, "tok", "cat", "src", "ds"))
                .containsExactly("first_name", "amount");
    }

    @Test
    void virtualDatasetColumnsComeFromTheSchema() {
        responses.put("/api/v3/catalog/by-path/cat/src/view",
                "{\"id\":\"abc\",\"schema\":{\"fields\":[{\"name\":\"a\"}]}}");

        assertThat(client.fetchDatasetColumnsWithoutQuery(baseUrl, "tok", "cat", "src", "view")).containsExactly("a");
    }

    @Test
    void datasetsWithoutAnIdOrSchemaFailWithAClearError() {
        responses.put("/api/v3/catalog/by-path/cat/src/noid", "{\"fields\":[]}");
        responses.put("/api/v3/catalog/by-path/cat/src/noschema", "{\"id\":\"abc\"}");

        assertThatThrownBy(() -> client.fetchDatasetColumnsWithoutQuery(baseUrl, "tok", "cat", "src", "noid"))
                .isInstanceOf(RuntimeException.class).hasMessageContaining("noid");
        assertThatThrownBy(() -> client.fetchDatasetColumnsWithoutQuery(baseUrl, "tok", "cat", "src", "noschema"))
                .isInstanceOf(RuntimeException.class).hasMessageContaining("noschema");
        assertThatThrownBy(() -> client.fetchDatasetColumnsWithoutQuery(baseUrl, "tok", "cat", "src", "missing"))
                .isInstanceOf(RuntimeException.class).hasMessageContaining("missing");
    }
}
