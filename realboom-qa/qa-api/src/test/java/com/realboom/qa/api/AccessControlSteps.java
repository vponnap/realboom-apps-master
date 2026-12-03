package com.realboom.qa.api;

import com.realboom.qa.core.Api;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;

import static org.assertj.core.api.Assertions.assertThat;

public class AccessControlSteps {
    private final World world;

    public AccessControlSteps(World world) {
        this.world = world;
    }

    @When("I call GET {string} on the {word} service without a token")
    public void getWithoutToken(String path, String service) {
        world.response = Api.get(service, path, null);
    }

    @When("I call GET {string} on the {word} service with a forged token")
    public void getWithForgedToken(String path, String service) {
        // Three dot-separated parts like a real JWT, but not signed by anyone we trust.
        world.response = Api.get(service, path,
                "eyJhbGciOiJIUzI1NiJ9.eyJzdWIiOiJmb3JnZWQtdXNlciJ9.invalidsignatureinvalidsignatureinvalidsig");
    }

    @When("I call GET {string} on the {word} service with my token")
    public void getWithMyToken(String path, String service) {
        world.response = Api.get(service, path, world.accessToken);
    }

    @Then("the request is refused as unauthorized")
    public void refusedAsUnauthorized() {
        assertThat(world.response.statusCode()).as("HTTP status (401 not signed in, or 403)").isIn(401, 403);
    }

    @Then("the request is accepted")
    public void accepted() {
        assertThat(world.response.statusCode()).as("HTTP status").isBetween(200, 299);
    }
}
