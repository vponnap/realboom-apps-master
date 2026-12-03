package com.realboom.qa.api;

import com.realboom.qa.core.Api;
import com.realboom.qa.core.Config;
import com.realboom.qa.core.UamClient;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;

import java.util.LinkedHashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** Steps that check who may do what: privileges enforced at the gateway, and organizations kept apart. */
public class UamAccessSteps {
    private final World world;

    public UamAccessSteps(World world) {
        this.world = world;
    }

    // ---- privileges, enforced by the gateway ------------------------------------------------------------------

    @When("I list the roles through the gateway")
    public void listRolesViaGateway() {
        world.response = Api.get("gateway", UamClient.ROLES_PATH, world.accessToken);
    }

    @When("I create a role through the gateway")
    public void createRoleViaGateway() {
        Map<String, Object> role = new LinkedHashMap<>();
        role.put("code", UamAdminSteps.uniqueName("QA_BLOCKED").toUpperCase());
        role.put("name", "Must not be created");
        role.put("permissions", java.util.Set.of());
        role.put("systemRole", false);
        world.response = Api.to("gateway")
                .header("Authorization", "Bearer " + world.accessToken)
                .body(UamClient.envelope(role))
                .post(UamClient.ROLES_PATH);
        if (world.response.statusCode() == 201) {
            // The server wrongly allowed it: still clean up, and the assertion in the scenario will fail.
            world.createdRoleIds.add(0, world.response.jsonPath().getString("responseObject.id"));
        }
    }

    @Then("the request is forbidden")
    public void forbidden() {
        assertThat(world.response.statusCode()).as("HTTP status of a request the role does not allow").isEqualTo(403);
    }

    // ---- organizations ----------------------------------------------------------------------------------------

    @Given("another organization exists")
    public void anotherOrganizationExists() {
        String code = UamAdminSteps.uniqueName("QA_ORG").toUpperCase();
        Map<String, Object> organization = new LinkedHashMap<>();
        organization.put("code", code);
        organization.put("name", "QA test organization");
        organization.put("description", "Created by the QA automation; safe to delete");
        organization.put("type", "CUSTOMER");
        organization.put("status", "ACTIVE");
        world.response = world.uam.call("POST", UamClient.ORGANIZATIONS_PATH, world.adminToken, organization);
        assertThat(world.response.statusCode()).as("creating the second organization").isEqualTo(201);
        world.organizationCode = code;
        world.organizationId = world.response.jsonPath().getString("responseObject.id");
        world.createdOrganizationIds.add(0, world.organizationId);
    }

    @When("I sign in to that organization as the QA admin")
    public void signInToOrganization() {
        world.remember(world.uam.loginToOrganization(
                Config.require("admin.username"), Config.require("admin.password"), world.organizationCode));
        assertThat(world.accessToken).as("access token for the other organization").isNotBlank();
    }

    @When("I list the roles")
    public void listRoles() {
        world.response = world.uam.call("GET", UamClient.ROLES_PATH + "?size=200", world.accessToken, null);
    }

    @When("I read the role from the first organization by its id")
    public void readRoleById() {
        world.response = world.uam.call("GET", UamClient.ROLES_PATH + "/" + world.roleId, world.accessToken, null);
    }

    @Then("the role from the first organization is not listed")
    public void roleNotListed() {
        assertThat(world.response.statusCode()).as("HTTP status").isEqualTo(200);
        assertThat(world.response.asString()).as("roles seen from the other organization").doesNotContain(world.roleCode);
    }

    // ---- per-user security information and self-service ------------------------------------------------------

    @When("I read the {word} of that user")
    public void readUserSection(String section) {
        world.response = world.uam.call("GET", UamClient.USERS_PATH + "/" + world.userId + "/" + section,
                world.adminToken, null);
    }

    @When("I read the {word} of that user without signing in")
    public void readUserSectionAnonymous(String section) {
        world.response = world.uam.call("GET", UamClient.USERS_PATH + "/" + world.userId + "/" + section, null, null);
    }

    @When("I read the permission catalog")
    public void readPermissions() {
        world.response = world.uam.call("GET", "/api/v1/uam/permissions?size=50", world.adminToken, null);
    }

    @When("I read the permission catalog without signing in")
    public void readPermissionsAnonymous() {
        world.response = world.uam.call("GET", "/api/v1/uam/permissions", null, null);
    }

    @When("I read my own privileges")
    public void readMyPrivileges() {
        world.response = world.uam.call("GET", "/api/v1/uam/identity/me/privileges", world.accessToken, null);
    }

    @Then("my privileges include {word}")
    public void privilegesInclude(String permission) {
        assertThat(world.response.statusCode()).as("HTTP status").isEqualTo(200);
        assertThat(world.response.asString()).contains("\"" + permission + "\"");
    }

    @Then("my privileges do not include {word}")
    public void privilegesExclude(String permission) {
        assertThat(world.response.statusCode()).as("HTTP status").isEqualTo(200);
        assertThat(world.response.asString()).doesNotContain("\"" + permission + "\"");
    }
}
