package com.realboom.qa.api;

import com.realboom.qa.core.Totp;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** Steps for turning on an authenticator app (TOTP) for a test account and signing in with it. */
public class UamMfaSteps {
    private static final String MFA_PATH = "/api/v1/uam/users/me/mfa";

    private final World world;
    private String mfaId;
    private String totpSecret;

    public UamMfaSteps(World world) {
        this.world = world;
    }

    @When("I start setting up an authenticator app")
    public void startEnrollment() {
        world.response = world.uam.call("POST", MFA_PATH + "/totp/enroll", world.accessToken, null);
        if (world.response.statusCode() == 201) {
            mfaId = world.response.jsonPath().getString("responseObject.id");
            totpSecret = world.response.jsonPath().getString("responseObject.secret");
        }
    }

    @Then("the set-up gives me a secret to scan")
    public void setupGivesSecret() {
        assertThat(world.response.statusCode()).as("HTTP status").isEqualTo(201);
        assertThat(totpSecret).as("authenticator secret").isNotBlank();
    }

    @When("I confirm the authenticator app with its current code")
    public void confirmWithCurrentCode() {
        world.response = world.uam.call("POST", MFA_PATH + "/" + mfaId + "/verify", world.accessToken,
                Map.of("code", Totp.now(totpSecret)));
    }

    @When("I confirm the authenticator app with the code {string}")
    public void confirmWithCode(String code) {
        world.response = world.uam.call("POST", MFA_PATH + "/" + mfaId + "/verify", world.accessToken,
                Map.of("code", code));
    }

    @Then("the authenticator app is confirmed")
    public void confirmed() {
        assertThat(world.response.statusCode()).as("HTTP status of the confirmation").isEqualTo(200);
    }

    @Then("the confirmation is refused")
    public void confirmationRefused() {
        assertThat(world.response.statusCode()).as("HTTP status of a wrong code").isBetween(400, 499);
    }

    @Then("the sign-in asks for the authenticator code")
    public void asksForCode() {
        assertThat(world.accessToken).as("no token before the code is given").isNullOrEmpty();
        assertThat(world.response.jsonPath().getBoolean("responseObject.mfaRequired")).isTrue();
    }

    @When("that user signs in with the password and the current authenticator code")
    public void signInWithCode() {
        world.remember(world.uam.loginWithTotp(world.username, UamAdminSteps.TEST_PASSWORD, Totp.now(totpSecret)));
    }

    @When("that user signs in with the password and the authenticator code {string}")
    public void signInWithWrongCode(String code) {
        world.remember(world.uam.loginWithTotp(world.username, UamAdminSteps.TEST_PASSWORD, code));
    }
}
