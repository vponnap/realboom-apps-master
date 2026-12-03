package com.realboom.qa.api;

import com.realboom.qa.core.UamClient;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;

import java.util.LinkedHashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** Steps for registration, forgotten passwords and changing one's own password. No real code is ever sent: these only use input the server must refuse, or accounts the test made. */
public class UamAccountSteps {
    private static final String AUTH = "/api/v1/uam/identity/auth";
    private static final String NEW_PASSWORD = "Qa!Changed#2026zB7";

    private final World world;

    public UamAccountSteps(World world) {
        this.world = world;
    }

    @When("I register with the name {string}, mobile {string} and email {string}")
    public void register(String name, String mobile, String email) {
        Map<String, Object> body = new LinkedHashMap<>();
        if (!name.isEmpty()) {
            body.put("name", name);
        }
        body.put("mobile", mobile);
        body.put("email", email);
        body.put("userType", "ADMIN");
        world.response = world.uam.call("POST", AUTH + "/register", null, body);
    }

    @When("I reset the password of that user with the code {string}")
    public void resetWithCode(String code) {
        world.response = world.uam.call("POST", AUTH + "/reset-password", null, resetBody(code, NEW_PASSWORD));
    }

    @When("I reset the password of that user with a new password of {string}")
    public void resetWithShortPassword(String newPassword) {
        world.response = world.uam.call("POST", AUTH + "/reset-password", null, resetBody("000000", newPassword));
    }

    @When("I change my password giving the old password {string}")
    public void changePasswordWithOld(String oldPassword) {
        world.response = changePassword(oldPassword, NEW_PASSWORD);
    }

    @When("I change my password to a new one")
    public void changePasswordToNew() {
        world.response = changePassword(UamAdminSteps.TEST_PASSWORD, NEW_PASSWORD);
    }

    @When("that user signs in with the old password")
    public void signInWithOldPassword() {
        world.remember(world.uam.login(world.username, UamAdminSteps.TEST_PASSWORD));
    }

    @When("that user signs in with the new password")
    public void signInWithNewPassword() {
        world.remember(world.uam.login(world.username, NEW_PASSWORD));
    }

    @Then("the request is refused without changing anything")
    public void refusedWithoutChange() {
        assertThat(world.response.statusCode()).as("HTTP status of a refused request").isBetween(400, 499);
    }

    @Then("the password is changed")
    public void passwordChanged() {
        assertThat(world.response.statusCode()).as("HTTP status of the password change").isBetween(200, 299);
    }

    private Map<String, Object> resetBody(String code, String newPassword) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("email", world.username + "@example.com");
        body.put("otp", code);
        body.put("newPassword", newPassword);
        body.put("userType", "ADMIN");
        return body;
    }

    private io.restassured.response.Response changePassword(String oldPassword, String newPassword) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("oldPassword", oldPassword);
        body.put("newPassword", newPassword);
        return world.uam.call("PATCH", "/api/v1/uam/users/me/password", world.accessToken, body);
    }
}
