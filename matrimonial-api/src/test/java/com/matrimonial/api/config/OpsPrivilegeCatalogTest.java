package com.matrimonial.api.config;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.core.type.filter.AnnotationTypeFilter;
import org.springframework.http.HttpMethod;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * Guards the gateway privilege catalog for the staff surface of this service. The gateway only protects a request when
 * a catalog entry matches both its path and its HTTP method; a method gap lets the call through unprotected. So every
 * mapping under {@code /ops/**} and {@code /agent/**} must have a {@code service = matrimony} entry for its method, and no entry may point at
 * an endpoint that does not exist (a stale entry hides a rename that left the real path unprotected).
 */
class OpsPrivilegeCatalogTest {

    private static final String CONTROLLER_PACKAGE = "com.matrimonial.api.controller";
    private static final String OPS_PREFIX = ApiPaths.BASE + "/ops/";
    private static final String AGENT_PREFIX = ApiPaths.BASE + "/agent/";
    private static final String SERVICE_SLUG = "matrimony";
    private static final Path GATEWAY_CATALOG = Path.of("..", "Rider_ApiGateway", "src", "main", "resources", "privilege.json");
    private static final Path UAM_CATALOG = Path.of("..", "Rider_UAM", "src", "main", "resources", "privilege.json");
    /** Staff endpoints that are deliberately left out of the catalog; there are none now that account provisioning lives in UAM. */
    private static final Set<String> NOT_CATALOGUED = Set.of();

    private record Endpoint(String method, String path) {
        @Override
        public String toString() {
            return method + " " + path;
        }
    }

    @Test
    void everyOpsEndpointHasACatalogEntryForItsMethod() throws IOException {
        JsonNode catalog = loadCatalog();
        List<String> missing = new ArrayList<>();
        for (Endpoint endpoint : opsEndpoints()) {
            if (NOT_CATALOGUED.contains(endpoint.toString())) {
                continue;
            }
            if (!hasEntry(catalog, endpoint)) {
                missing.add(endpoint.toString());
            }
        }
        assertTrue(missing.isEmpty(), "ops/agent endpoints with no privilege.json entry for their method "
                + "(the gateway would let them through unprotected): " + missing);
    }

    @Test
    void everyMatrimonyCatalogEntryPointsAtARealEndpoint() throws IOException {
        JsonNode catalog = loadCatalog();
        List<Endpoint> endpoints = opsEndpoints();
        List<String> stale = new ArrayList<>();
        for (JsonNode entry : catalog) {
            if (!SERVICE_SLUG.equals(entry.path("service").asText())) {
                continue;
            }
            String apipath = entry.path("apipath").asText();
            String operation = entry.path("operation").asText();
            boolean found = endpoints.stream().anyMatch(e ->
                    normalise(e.path()).equals(normalise(apipath)) && operationAllows(operation, e.method()));
            if (!found) {
                stale.add(entry.path("name").asText() + " " + operation + " " + apipath);
            }
        }
        assertTrue(stale.isEmpty(), "matrimony catalog entries with no matching controller mapping: " + stale);
    }

    @Test
    void catalogEntriesAreWellFormedAndUnique() throws IOException {
        JsonNode catalog = loadCatalog();
        Set<Integer> ids = new TreeSet<>();
        Set<String> names = new TreeSet<>();
        for (JsonNode entry : catalog) {
            assertTrue(ids.add(entry.path("privilegeId").asInt()), "duplicate privilegeId " + entry.path("privilegeId"));
            assertTrue(names.add(entry.path("name").asText()), "duplicate name " + entry.path("name"));
            if (SERVICE_SLUG.equals(entry.path("service").asText())) {
                String apipath = entry.path("apipath").asText();
                assertTrue(apipath.startsWith(OPS_PREFIX) || apipath.startsWith(AGENT_PREFIX),
                        "customer self-service endpoints stay uncatalogued, but " + entry.path("name").asText()
                                + " is outside /ops and /agent");
                assertTrue(entry.path("name").asText().matches("MATRIMONY_[A-Z0-9_]+"), entry.path("name").asText());
            }
        }
    }

    @Test
    void theTwoCatalogCopiesStayIdentical() throws IOException {
        assumeTrue(Files.exists(GATEWAY_CATALOG) && Files.exists(UAM_CATALOG), "Rider_ApiGateway / Rider_UAM not checked out next to this module");
        assertEquals(Files.readString(GATEWAY_CATALOG, StandardCharsets.UTF_8), Files.readString(UAM_CATALOG, StandardCharsets.UTF_8),
                "Rider_ApiGateway and Rider_UAM privilege.json must be byte-identical");
    }

    private boolean hasEntry(JsonNode catalog, Endpoint endpoint) {
        for (JsonNode entry : catalog) {
            if (SERVICE_SLUG.equals(entry.path("service").asText())
                    && normalise(entry.path("apipath").asText()).equals(normalise(endpoint.path()))
                    && operationAllows(entry.path("operation").asText(), endpoint.method())) {
                return true;
            }
        }
        return false;
    }

    /** Mirrors the gateway: CREATE=POST, READ/LIST=GET, UPDATE=PUT/PATCH, DELETE=DELETE, anything else (MANAGE) = any method. */
    private static boolean operationAllows(String operation, String method) {
        return switch (operation) {
            case "CREATE" -> HttpMethod.POST.name().equals(method);
            case "READ", "LIST" -> HttpMethod.GET.name().equals(method);
            case "UPDATE" -> HttpMethod.PUT.name().equals(method) || HttpMethod.PATCH.name().equals(method);
            case "DELETE" -> HttpMethod.DELETE.name().equals(method);
            default -> true;
        };
    }

    /** The gateway matches {id} as a single-segment wildcard; compare on that basis. */
    private static String normalise(String path) {
        return path.replaceAll("\\{[^/]+}", "*");
    }

    private JsonNode loadCatalog() throws IOException {
        assumeTrue(Files.exists(GATEWAY_CATALOG), "Rider_ApiGateway/src/main/resources/privilege.json not found next to this module");
        return new ObjectMapper().readTree(Files.readString(GATEWAY_CATALOG, StandardCharsets.UTF_8));
    }

    private List<Endpoint> opsEndpoints() {
        List<Endpoint> result = new ArrayList<>();
        ClassPathScanningCandidateComponentProvider scanner = new ClassPathScanningCandidateComponentProvider(false);
        scanner.addIncludeFilter(new AnnotationTypeFilter(RestController.class));
        for (BeanDefinition definition : scanner.findCandidateComponents(CONTROLLER_PACKAGE)) {
            Class<?> controller = classOf(definition.getBeanClassName());
            RequestMapping base = AnnotatedElementUtils.findMergedAnnotation(controller, RequestMapping.class);
            String basePath = base == null || base.path().length == 0 ? "" : base.path()[0];
            for (Method method : controller.getDeclaredMethods()) {
                RequestMapping mapping = AnnotatedElementUtils.findMergedAnnotation(method, RequestMapping.class);
                if (mapping == null) {
                    continue;
                }
                String sub = mapping.path().length == 0 ? "" : mapping.path()[0];
                String full = basePath + sub;
                if (!full.startsWith(OPS_PREFIX) && !full.startsWith(AGENT_PREFIX)) {
                    continue;
                }
                for (RequestMethod requestMethod : mapping.method()) {
                    result.add(new Endpoint(requestMethod.name(), full));
                }
            }
        }
        assertTrue(result.size() > 50, "controller scan found suspiciously few ops endpoints: " + result.size());
        return result;
    }

    private static Class<?> classOf(String name) {
        try {
            return Class.forName(name);
        } catch (ClassNotFoundException e) {
            throw new IllegalStateException("Controller class not loadable: " + name, e);
        }
    }
}
