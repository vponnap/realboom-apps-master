package com.realboom.qa.api;

import com.realboom.qa.core.Config;
import com.realboom.qa.core.UamClient;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import org.junit.jupiter.api.Assumptions;

import static org.assertj.core.api.Assertions.assertThat;

public class UamSessionSteps {
    private final World world;

    public UamSessionSteps(World world) {
        this.world = world;
    }

    @When("I refresh the session with a made-up refresh token")
    public void refreshWithFake() {
        world.response = world.uam.refresh("not-a-real-refresh-token-" + System.nanoTime());
    }

    @When("I refresh the session with my refresh token")
    public void refreshWithMine() {
        assertThat(world.refreshToken).as("a refresh token from sign-in").isNotBlank();
        world.usedRefreshToken = world.refreshToken;
        world.response = world.uam.refresh(world.refreshToken);
        String newAccess = UamClient.tokenOf(world.response);
        if (newAccess != null) {
            world.accessToken = newAccess;
        }
        String newRefresh = UamClient.refreshTokenOf(world.response);
        if (newRefresh != null) {
            world.refreshToken = newRefresh;
        }
    }

    @When("I refresh the session with the refresh token I used before")
    public void refreshWithOld() {
        assertThat(world.usedRefreshToken).as("an earlier refresh token").isNotBlank();
        world.response = world.uam.refresh(world.usedRefreshToken);
    }

    @When("I sign out")
    public void signOut() {
        // Remember the refresh token we signed in with: after sign-out it must be dead.
        world.usedRefreshToken = world.refreshToken;
        world.response = world.uam.logout(world.accessToken);
    }

    @When("I sign out without being signed in")
    public void signOutAnonymous() {
        world.response = world.uam.logout(null);
    }

    @Then("the session is refreshed")
    public void refreshed() {
        assertThat(world.response.statusCode()).as("HTTP status").isEqualTo(200);
        assertThat(UamClient.tokenOf(world.response)).as("new access token").isNotBlank();
    }

    @Then("the refresh is refused")
    public void refreshRefused() {
        assertThat(world.response.statusCode()).as("HTTP status of a refused refresh").isBetween(400, 499);
    }

    @Then("the sign-out succeeds")
    public void signOutOk() {
        assertThat(world.response.statusCode()).as("HTTP status").isEqualTo(200);
    }

    // --- OTP limits (these send a real SMS unless the environment uses an SMS stub) ---

    @Given("an OTP test phone number is configured")
    public void otpPhoneConfigured() {
        Assumptions.assumeTrue(Config.find("otp.test.phone") != null,
                "Set QA_OTP_TEST_PHONE (a number you control, or one the SMS stub accepts) to run the OTP limit scenarios");
    }

    @When("I request a sign-in code for the test phone number twice in a row")
    public void requestOtpTwice() {
        String phone = Config.require("otp.test.phone");
        world.uam.sendPhoneOtp(phone);
        world.response = world.uam.sendPhoneOtp(phone);
    }

    @Then("the second request is refused for asking too soon")
    public void tooSoon() {
        assertThat(world.response.statusCode()).as("HTTP status of the repeat request (429 = cooldown)").isEqualTo(429);
    }
}
