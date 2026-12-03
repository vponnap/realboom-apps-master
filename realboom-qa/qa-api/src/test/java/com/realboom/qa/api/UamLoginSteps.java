package com.realboom.qa.api;

import com.realboom.qa.core.Config;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import org.junit.jupiter.api.Assumptions;

import static org.assertj.core.api.Assertions.assertThat;

public class UamLoginSteps {
    private final World world;

    public UamLoginSteps(World world) {
        this.world = world;
    }

    @Given("the QA admin credentials are configured")
    public void adminCredentialsConfigured() {
        // Skips (does not fail) the scenario on a machine that has no credentials, with the reason in the report.
        Assumptions.assumeTrue(Config.find("admin.username") != null && Config.find("admin.password") != null,
                "Set QA_ADMIN_USERNAME and QA_ADMIN_PASSWORD to run the scenarios that need a real account");
    }

    @When("I sign in with the QA admin credentials")
    public void signInAsAdmin() {
        world.remember(world.uam.login(Config.require("admin.username"), Config.require("admin.password")));
    }

    @Given("I am signed in as the QA admin")
    public void signedInAsAdmin() {
        adminCredentialsConfigured();
        signInAsAdmin();
        assertThat(world.accessToken).as("access token after sign-in").isNotBlank();
        world.adminToken = world.accessToken;
    }

    @When("I sign in as {string} with password {string}")
    public void signInAs(String username, String password) {
        world.remember(world.uam.login(username, password));
    }

    @When("I sign in with an empty request")
    public void signInEmpty() {
        world.remember(world.uam.loginWithEmptyRequest());
    }

    @Then("the sign-in succeeds with a token")
    public void signInSucceeds() {
        assertThat(world.response.statusCode()).as("HTTP status").isEqualTo(200);
        assertThat(world.accessToken).as("access token in the response").isNotBlank();
    }

    @Then("the sign-in is refused")
    public void signInRefused() {
        assertThat(world.response.statusCode()).as("HTTP status of a refused sign-in").isBetween(400, 499);
    }

    @Then("no token is returned")
    public void noToken() {
        assertThat(world.response.asString()).as("response body").doesNotContain("\"token\"").doesNotContain("\"accessToken\"");
    }
}
