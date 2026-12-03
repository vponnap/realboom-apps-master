package com.realboom.qa.api;

import com.realboom.qa.core.Api;
import com.realboom.qa.core.Config;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import org.junit.jupiter.api.Assumptions;

import java.nio.charset.StandardCharsets;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** Steps for customer accounts, file uploads and "should not be exposed" checks. */
public class PlatformSteps {
    private final World world;

    public PlatformSteps(World world) {
        this.world = world;
    }

    @Given("I am signed in as customer {word}")
    public void signedInAsCustomer(String which) {
        String key = "customer." + which.toLowerCase();
        Assumptions.assumeTrue(Config.find(key + ".username") != null && Config.find(key + ".password") != null,
                "Set QA_CUSTOMER_" + which.toUpperCase() + "_USERNAME and QA_CUSTOMER_" + which.toUpperCase()
                        + "_PASSWORD (a test customer that can sign in with a password) to run this scenario");
        world.remember(world.uam.login(Config.require(key + ".username"), Config.require(key + ".password")));
        assertThat(world.accessToken).as("access token for customer " + which).isNotBlank();
    }

    @When("I call GET {string} on the {word} service with an id that does not exist")
    public void getUnknownId(String path, String service) {
        world.response = Api.get(service, path.replace("{id}", java.util.UUID.randomUUID().toString()), world.accessToken);
    }

    @When("I upload a file named {string} to DMS in category {string} without a token")
    public void uploadAnonymous(String fileName, String category) {
        world.response = upload(fileName, category, null);
    }

    @When("I upload a file named {string} to DMS in category {string} as the QA admin")
    public void uploadAsAdmin(String fileName, String category) {
        world.response = upload(fileName, category, world.accessToken);
    }

    private static io.restassured.response.Response upload(String fileName, String category, String token) {
        // A tiny fake file. For "dangerous" names the content type claims it is a picture, which a good server must not trust.
        byte[] content = "MZ not a real program, a QA test file".getBytes(StandardCharsets.UTF_8);
        return Api.upload("dms", "/api/v1/dms/documents", token, fileName, "image/png", content,
                Map.of("category", category, "ownerId", "qa-test-owner"));
    }

    @Then("the request is accepted or reports that no profile exists yet")
    public void acceptedOrNoProfile() {
        assertThat(world.response.statusCode()).as("HTTP status (200, or 404 for a new member)").isIn(200, 404);
    }

    @Then("the request is not allowed")
    public void notAllowed() {
        assertThat(world.response.statusCode()).as("HTTP status (401 or 403)").isIn(401, 403);
    }

    @Then("the data is not exposed")
    public void notExposed() {
        // Never a 2xx; 403 or 404 are both fine (404 hides that the thing exists).
        assertThat(world.response.statusCode()).as("HTTP status").isIn(400, 401, 403, 404);
    }

    @Then("the upload is refused")
    public void uploadRefused() {
        assertThat(world.response.statusCode()).as("HTTP status of a refused upload").isBetween(400, 499);
    }
}
