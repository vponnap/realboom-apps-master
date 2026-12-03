package com.realboom.qa.api;

import com.realboom.qa.core.Api;
import com.realboom.qa.core.UamClient;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import io.qameta.allure.Allure;
import io.restassured.response.Response;
import io.restassured.specification.RequestSpecification;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.function.IntPredicate;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Checks the whole privilege catalog (the 850-odd endpoints in {@code data/protected-endpoints.csv}) through the gateway:
 * anonymous callers are refused on every endpoint, a signed-in user whose role has no permissions is refused (403) on every one,
 * and the QA admin gets a clean "not found" (never a server error) for ids that do not exist. All the wrong answers are listed
 * together. Requests carry an id that does not exist and an empty body, so nothing real can be created, changed or deleted.
 */
public class PrivilegeMatrixSteps {
    private static final String ENDPOINTS_FILE = "/data/protected-endpoints.csv";

    private record Endpoint(String method, String path, String privilege, String service, boolean hasParameter) {
        String label() {
            return "[" + service + "] " + method + " " + path + " (" + privilege + ")";
        }
    }

    private final World world;
    private final List<String> problems = new ArrayList<>();
    private int called;

    public PrivilegeMatrixSteps(World world) {
        this.world = world;
    }

    @When("I call every endpoint of the privilege catalog without a token")
    public void anonymousEverything() {
        sweep(endpoints(false), null, status -> status == 401 || status == 403, "without a token, expected 401 or 403");
    }

    @When("I call every endpoint of the privilege catalog as that user")
    public void noPermissionUserEverything() {
        sweep(endpoints(false), world.accessToken, status -> status == 403, "for a user with no permissions, expected 403");
    }

    @When("I call every read endpoint that takes an id, with an id that does not exist, as the QA admin")
    public void adminUnknownIds() {
        List<Endpoint> reads = endpoints(true).stream()
                .filter(e -> e.method().equals("GET") && e.hasParameter()).toList();
        // A clean answer is "not found" (or "bad request" when the id has a format); a refusal means the admin lacks the privilege,
        // and a server error means the service crashed on an unknown id.
        sweep(reads, world.adminToken, status -> status != 401 && status != 403 && status < 500 && status > 0,
                "as the QA admin, expected 404 or 400 and never a refusal or a server error");
    }

    @Then("no endpoint behaved wrongly in the privilege catalog")
    public void noProblems() {
        Allure.addAttachment("Endpoints checked", "text/plain", called + " calls made, " + problems.size() + " with a problem");
        assertThat(problems).as(problems.size() + " of " + called + " calls got a wrong answer").isEmpty();
    }

    private void sweep(List<Endpoint> list, String token, IntPredicate acceptable, String expectation) {
        for (Endpoint endpoint : list) {
            called++;
            int status = statusOf(endpoint, token);
            if (!acceptable.test(status)) {
                problems.add(endpoint.label() + ": answered " + (status < 0 ? "nothing" : status) + " " + expectation);
            }
        }
    }

    private static int statusOf(Endpoint endpoint, String token) {
        try {
            RequestSpecification spec = Api.to("gateway");
            if (token != null) {
                spec = spec.header("Authorization", "Bearer " + token);
            }
            Response response;
            switch (endpoint.method()) {
                case "GET" -> response = spec.get(endpoint.path());
                case "DELETE" -> response = spec.delete(endpoint.path());
                case "PUT" -> response = spec.body(UamClient.envelope(java.util.Map.of())).put(endpoint.path());
                default -> response = spec.body(UamClient.envelope(java.util.Map.of())).post(endpoint.path());
            }
            return response.statusCode();
        } catch (RuntimeException e) {
            return -1;
        }
    }

    private static List<Endpoint> endpoints(boolean includeParameterised) {
        List<Endpoint> list = new ArrayList<>();
        try (InputStream in = PrivilegeMatrixSteps.class.getResourceAsStream(ENDPOINTS_FILE)) {
            assertThat(in).as("the endpoint list " + ENDPOINTS_FILE).isNotNull();
            BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
            String line;
            while ((line = reader.readLine()) != null) {
                String trimmed = line.trim();
                if (trimmed.isEmpty() || trimmed.startsWith("#")) {
                    continue;
                }
                String[] p = trimmed.split(",", 5);
                boolean parameterised = p.length > 4 && p[4].trim().equals("param");
                if (ServiceFilter.selected(p[3].trim())) {
                    list.add(new Endpoint(p[0].trim(), p[1].trim(), p[2].trim(), p[3].trim(), parameterised));
                }
            }
        } catch (IOException e) {
            throw new IllegalStateException("Cannot read " + ENDPOINTS_FILE, e);
        }
        return list;
    }
}
