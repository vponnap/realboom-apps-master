package com.realboom.qa.api;

import com.realboom.qa.core.UamClient;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import io.restassured.response.Response;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/** Steps for managing users and roles through the UAM API as the QA admin. Everything created is removed by {@link CleanupHooks}. */
public class UamAdminSteps {
    /** Meets the password rules; only ever used for throw-away QA accounts. */
    public static final String TEST_PASSWORD = "Qa!Test#2026xA9";

    private final World world;

    public UamAdminSteps(World world) {
        this.world = world;
    }

    // ---- users -----------------------------------------------------------------------------------------------

    @When("I create a user with a unique username")
    public void createUser() {
        createUserWithRoles(List.of());
    }

    @When("I create a user with the same username again")
    public void createDuplicateUser() {
        world.response = createUserCall(world.adminToken, userBody(world.username, List.of()));
    }

    @When("I create a user without a username")
    public void createUserWithoutUsername() {
        Map<String, Object> body = userBody(null, List.of());
        body.remove("username");
        world.response = createUserCall(world.adminToken, body);
    }

    @When("I create a user with the email {string}")
    public void createUserWithEmail(String email) {
        Map<String, Object> body = userBody(uniqueName("qa_user"), List.of());
        body.put("email", email);
        world.response = createUserCall(world.adminToken, body);
    }

    @When("I create a user without signing in")
    public void createUserAnonymous() {
        world.response = createUserCall(null, userBody(uniqueName("qa_user"), List.of()));
    }

    @Given("a user with that role exists")
    public void userWithRole() {
        createUserWithRoles(List.of(world.roleCode));
        assertThat(world.response.statusCode()).as("creating the test user").isEqualTo(201);
    }

    @Given("an active user exists")
    public void activeUserExists() {
        createUser();
        assertThat(world.response.statusCode()).as("creating the test user").isEqualTo(201);
    }

    @When("I read that user")
    public void readUser() {
        world.response = world.uam.call("GET", UamClient.USERS_PATH + "/" + world.userId, world.adminToken, null);
    }

    @When("I change the full name of that user to {string}")
    public void renameUser(String fullName) {
        Map<String, Object> body = userBody(world.username, List.of());
        body.put("fullName", fullName);
        body.remove("password");
        world.response = world.uam.call("PUT", UamClient.USERS_PATH + "/" + world.userId, world.adminToken, body);
    }

    @When("I set the status of that user to {word}")
    public void setStatus(String status) {
        world.response = world.uam.call("PATCH", UamClient.USERS_PATH + "/" + world.userId + "/status?status=" + status,
                world.adminToken, null);
    }

    @When("I delete that user")
    public void deleteUser() {
        world.response = world.uam.call("DELETE", UamClient.USERS_PATH + "/" + world.userId, world.adminToken, null);
        if (world.response.statusCode() < 300) {
            world.createdUserIds.remove(world.userId);
        }
    }

    @When("I search the users for that username")
    public void searchUsers() {
        world.response = world.uam.request()
                .header("Authorization", "Bearer " + world.adminToken)
                .queryParam("search", world.username)
                .get(UamClient.USERS_PATH);
    }

    @When("that user signs in")
    public void thatUserSignsIn() {
        world.remember(world.uam.login(world.username, TEST_PASSWORD));
    }

    @Then("the user is created")
    public void userCreated() {
        assertThat(world.response.statusCode()).as("HTTP status of the create").isEqualTo(201);
        assertThat(world.userId).as("id of the new user").isNotBlank();
    }

    @Then("the user details show the username")
    public void userShowsUsername() {
        assertThat(world.response.statusCode()).as("HTTP status").isEqualTo(200);
        assertThat(world.response.jsonPath().getString("responseObject.username")).isEqualTo(world.username);
    }

    @Then("the user details show the full name {string}")
    public void userShowsFullName(String fullName) {
        assertThat(world.response.statusCode()).as("HTTP status").isEqualTo(200);
        assertThat(world.response.jsonPath().getString("responseObject.fullName")).isEqualTo(fullName);
    }

    @Then("the user status is {word}")
    public void userStatusIs(String status) {
        assertThat(world.response.statusCode()).as("HTTP status").isEqualTo(200);
        assertThat(world.response.jsonPath().getString("responseObject.status")).isEqualTo(status);
    }

    @Then("the search finds that user")
    public void searchFindsUser() {
        assertThat(world.response.statusCode()).as("HTTP status").isEqualTo(200);
        assertThat(world.response.asString()).contains(world.username);
    }

    @Then("the request is refused because the username is already in use")
    public void refusedDuplicate() {
        assertThat(world.response.statusCode()).as("HTTP status of a duplicate").isEqualTo(409);
    }

    @Then("the request is refused as invalid")
    public void refusedInvalid() {
        assertThat(world.response.statusCode()).as("HTTP status of invalid input").isEqualTo(400);
    }

    @Then("the item can no longer be found")
    public void itemGone() {
        assertThat(world.response.statusCode()).as("HTTP status of a deleted item").isEqualTo(404);
    }

    @Then("the delete succeeds")
    public void deleteSucceeds() {
        assertThat(world.response.statusCode()).as("HTTP status of the delete").isIn(200, 204);
    }

    // ---- roles -----------------------------------------------------------------------------------------------

    @When("I create a role with a unique code")
    public void createRole() {
        createRoleWithPermissions(Set.of());
    }

    @Given("a role that may only view roles exists")
    public void viewOnlyRole() {
        createRoleWithPermissions(Set.of("ROLE_LIST", "ROLE_READ"));
        assertThat(world.response.statusCode()).as("creating the view-only role").isEqualTo(201);
    }

    @Given("a role with no permissions exists")
    public void emptyRole() {
        createRole();
        assertThat(world.response.statusCode()).as("creating the empty role").isEqualTo(201);
    }

    @When("I create a role with the same code again")
    public void createDuplicateRole() {
        world.response = world.uam.call("POST", UamClient.ROLES_PATH, world.adminToken, roleBody(world.roleCode, Set.of()));
    }

    @When("I create a role without signing in")
    public void createRoleAnonymous() {
        world.response = world.uam.call("POST", UamClient.ROLES_PATH, null, roleBody(uniqueName("QA_ROLE"), Set.of()));
    }

    @When("I read that role")
    public void readRole() {
        world.response = world.uam.call("GET", UamClient.ROLES_PATH + "/" + world.roleId, world.adminToken, null);
    }

    @When("I change the description of that role to {string}")
    public void changeRoleDescription(String description) {
        Map<String, Object> body = roleBody(world.roleCode, Set.of());
        body.put("description", description);
        world.response = world.uam.call("PUT", UamClient.ROLES_PATH + "/" + world.roleId, world.adminToken, body);
    }

    @When("I delete that role")
    public void deleteRole() {
        world.response = world.uam.call("DELETE", UamClient.ROLES_PATH + "/" + world.roleId, world.adminToken, null);
        if (world.response.statusCode() < 300) {
            world.createdRoleIds.remove(world.roleId);
        }
    }

    @When("I search the roles for that code")
    public void searchRoles() {
        world.response = world.uam.request()
                .header("Authorization", "Bearer " + world.adminToken)
                .queryParam("code", world.roleCode)
                .get(UamClient.ROLES_PATH);
    }

    @Then("the role is created")
    public void roleCreated() {
        assertThat(world.response.statusCode()).as("HTTP status of the create").isEqualTo(201);
        assertThat(world.roleId).as("id of the new role").isNotBlank();
    }

    @Then("the role details show the code")
    public void roleShowsCode() {
        assertThat(world.response.statusCode()).as("HTTP status").isEqualTo(200);
        assertThat(world.response.jsonPath().getString("responseObject.code")).isEqualTo(world.roleCode);
    }

    @Then("the role details show the description {string}")
    public void roleShowsDescription(String description) {
        assertThat(world.response.statusCode()).as("HTTP status").isEqualTo(200);
        assertThat(world.response.jsonPath().getString("responseObject.description")).isEqualTo(description);
    }

    @Then("the search finds that role")
    public void searchFindsRole() {
        assertThat(world.response.statusCode()).as("HTTP status").isEqualTo(200);
        assertThat(world.response.asString()).contains(world.roleCode);
    }

    // ---- helpers shared with the other UAM steps ------------------------------------------------------------

    /** "98" followed by 8 digits taken from the clock, so every test user gets a different number. */
    static String uniquePhone() {
        String digits = Long.toString(System.nanoTime());
        return "98" + digits.substring(Math.max(0, digits.length() - 8));
    }

    static String uniqueName(String prefix) {
        return prefix + "_" + Long.toString(System.nanoTime(), 36);
    }

    private void createUserWithRoles(List<String> roles) {
        String name = uniqueName("qa_user");
        world.username = name;
        world.response = createUserCall(world.adminToken, userBody(name, roles));
        if (world.response.statusCode() == 201) {
            world.userId = world.response.jsonPath().getString("responseObject.id");
            world.createdUserIds.add(0, world.userId);
        }
    }

    private Response createUserCall(String token, Map<String, Object> body) {
        return world.uam.call("POST", UamClient.USERS_PATH, token, body);
    }

    private static Map<String, Object> userBody(String username, List<String> roles) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("username", username);
        body.put("password", TEST_PASSWORD);
        body.put("fullName", "QA Test User");
        body.put("userType", "ADMIN");
        body.put("email", (username == null ? "qa" : username) + "@example.com");
        // Every account needs a phone number (the server stores it as required): a made-up, unique Indian mobile number.
        body.put("phoneNumber", uniquePhone());
        body.put("roles", roles);
        body.put("status", "ACTIVE");
        return body;
    }

    private void createRoleWithPermissions(Set<String> permissions) {
        String code = uniqueName("QA_ROLE").toUpperCase();
        world.roleCode = code;
        world.response = world.uam.call("POST", UamClient.ROLES_PATH, world.adminToken, roleBody(code, permissions));
        if (world.response.statusCode() == 201) {
            world.roleId = world.response.jsonPath().getString("responseObject.id");
            world.createdRoleIds.add(0, world.roleId);
        }
    }

    private static Map<String, Object> roleBody(String code, Set<String> permissions) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("code", code);
        body.put("name", "QA test role");
        body.put("description", "Created by the QA automation; safe to delete");
        body.put("permissions", permissions);
        body.put("systemRole", false);
        return body;
    }
}
