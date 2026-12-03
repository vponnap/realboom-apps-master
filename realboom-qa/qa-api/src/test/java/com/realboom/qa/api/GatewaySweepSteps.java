package com.realboom.qa.api;

import com.realboom.qa.core.Api;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import io.qameta.allure.Allure;
import io.restassured.response.Response;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Calls every read-only endpoint of the platform (the list in {@code data/protected-get-endpoints.csv}, taken from the privilege
 * catalog) through the gateway, once without a token and once as the QA admin, and reports ALL the endpoints that behave wrongly
 * together. Only GET requests are sent, so nothing is created, changed or deleted.
 */
public class GatewaySweepSteps {
    private static final String ENDPOINTS_FILE = "/data/protected-get-endpoints.csv";

    private final World world;
    private final List<String> problems = new ArrayList<>();
    private int called;

    public GatewaySweepSteps(World world) {
        this.world = world;
    }

    @When("I call every read-only endpoint through the gateway without a token")
    public void callAllAnonymous() {
        for (String[] endpoint : endpoints()) {
            called++;
            int status = statusOf(endpoint[0], null);
            if (status != 401 && status != 403) {
                problems.add(endpoint[0] + " (" + endpoint[1] + "): answered " + status + " without a token, expected 401 or 403");
            }
        }
    }

    @When("I call every read-only endpoint through the gateway as the QA admin")
    public void callAllAsAdmin() {
        for (String[] endpoint : endpoints()) {
            called++;
            int status = statusOf(endpoint[0], world.accessToken);
            // 400 and 422 mean the call arrived but needs parameters; they are fine here. Refusals, missing routes and server errors are not.
            if (status == 401 || status == 403) {
                problems.add(endpoint[0] + " (" + endpoint[1] + "): the admin was refused with " + status);
            } else if (status == 404) {
                problems.add(endpoint[0] + " (" + endpoint[1] + "): route not found (404): is the service running and routed?");
            } else if (status >= 500 || status < 0) {
                problems.add(endpoint[0] + " (" + endpoint[1] + "): " + (status < 0 ? "no answer" : "server error " + status));
            }
        }
    }

    @Then("no endpoint behaved wrongly")
    public void noProblems() {
        Allure.addAttachment("Endpoints checked", "text/plain", called + " endpoints checked, " + problems.size() + " with a problem");
        assertThat(problems).as(problems.size() + " of " + called + " endpoints behaved wrongly").isEmpty();
    }

    private static int statusOf(String path, String token) {
        try {
            Response response = Api.get("gateway", path, token);
            return response.statusCode();
        } catch (RuntimeException e) {
            return -1;
        }
    }

    private static List<String[]> endpoints() {
        List<String[]> list = new ArrayList<>();
        try (InputStream in = GatewaySweepSteps.class.getResourceAsStream(ENDPOINTS_FILE)) {
            assertThat(in).as("the endpoint list " + ENDPOINTS_FILE).isNotNull();
            BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
            String line;
            while ((line = reader.readLine()) != null) {
                String trimmed = line.trim();
                if (trimmed.isEmpty() || trimmed.startsWith("#")) {
                    continue;
                }
                String[] parts = trimmed.split(",", 3);
                String service = parts.length > 2 ? parts[2].trim() : "";
                if (ServiceFilter.selected(service)) {
                    list.add(new String[] {parts[0].trim(), "[" + service + "] " + (parts.length > 1 ? parts[1].trim() : "")});
                }
            }
        } catch (IOException e) {
            throw new IllegalStateException("Cannot read " + ENDPOINTS_FILE, e);
        }
        return list;
    }
}
