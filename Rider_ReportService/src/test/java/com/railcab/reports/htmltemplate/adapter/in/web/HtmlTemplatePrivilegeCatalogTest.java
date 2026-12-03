package com.railcab.reports.htmltemplate.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

/**
 * Every HTML-template endpoint is protected by the gateway: it has an entry in {@code privilege.json} (identical in
 * Rider_UAM and Rider_ApiGateway) with its own privilege, the operation the gateway matches to its HTTP method, and a
 * name whose last word says what it does. Reading templates stays on the existing template privileges.
 */
class HtmlTemplatePrivilegeCatalogTest {

    private static final Path UAM_COPY = Path.of("../Rider_UAM/src/main/resources/privilege.json");
    private static final Path GATEWAY_COPY = Path.of("../Rider_ApiGateway/src/main/resources/privilege.json");

    /** Expected privilege per endpoint (method + path). */
    private static final Map<String, String> EXPECTED = Map.of(
            "POST /api/v1/reports/template-config/html/create", "REPORTS_HTML_TEMPLATE_CREATE",
            "POST /api/v1/reports/template-config/html/update", "REPORTS_HTML_TEMPLATE_SAVE",
            "POST /api/v1/reports/template-config/html/delete", "REPORTS_HTML_TEMPLATE_REMOVE",
            "POST /api/v1/reports/template-config/html/preview", "REPORTS_HTML_TEMPLATE_PREVIEW_CREATE",
            "GET /api/v1/reports/template-config/html/starter", "REPORTS_HTML_TEMPLATE_GUIDE_READ");

    private static final Map<String, String> OPERATION_BY_METHOD = Map.of("POST", "CREATE", "GET", "READ");

    private static Map<String, JsonNode> byPath;

    @BeforeAll
    static void load() throws IOException {
        JsonNode catalog = new ObjectMapper().readTree(Files.readString(UAM_COPY));
        byPath = new HashMap<>();
        for (JsonNode entry : catalog) {
            byPath.put(entry.get("apipath").asText(), entry);
        }
    }

    @Test
    void bothCatalogueCopiesAreIdentical() throws IOException {
        assertThat(Files.readString(GATEWAY_COPY)).isEqualTo(Files.readString(UAM_COPY));
    }

    @Test
    void everyControllerEndpointHasItsOwnPrivilegeWithTheMatchingOperation() {
        Map<String, String> found = new HashMap<>();
        for (Method method : HtmlTemplateController.class.getDeclaredMethods()) {
            String path = null;
            String http = null;
            if (method.isAnnotationPresent(PostMapping.class)) {
                path = method.getAnnotation(PostMapping.class).value()[0];
                http = "POST";
            } else if (method.isAnnotationPresent(GetMapping.class)) {
                path = method.getAnnotation(GetMapping.class).value()[0];
                http = "GET";
            }
            if (path == null) {
                continue;
            }
            String full = HtmlTemplateApiPaths.BASE + path;
            JsonNode entry = byPath.get(full);
            assertThat(entry).as("catalogue entry for %s", full).isNotNull();
            assertThat(entry.get("operation").asText()).isEqualTo(OPERATION_BY_METHOD.get(http));
            assertThat(entry.get("service").asText()).isEqualTo("rider-reports");
            assertThat(entry.get("description").asText()).startsWith("Allows ").endsWith(".");
            found.put(http + " " + full, entry.get("name").asText());
        }
        assertThat(found).isEqualTo(EXPECTED);
    }

    @Test
    void readingTemplatesStaysOnTheExistingPrivileges() {
        assertThat(byPath.get("/api/v1/reports/template-config/inq").get("name").asText())
                .isEqualTo("REPORTS_TEMPLATE_DETAIL_QUERY");
        assertThat(byPath.get("/api/v1/reports/template-config/create").get("name").asText())
                .isEqualTo("REPORTS_TEMPLATE_CREATE");
    }
}
