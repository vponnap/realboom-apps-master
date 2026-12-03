package com.realboom.qa.ui;

import com.realboom.qa.core.Config;
import com.realboom.qa.core.UamClient;
import io.cucumber.java.After;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import io.restassured.response.Response;
import org.openqa.selenium.By;
import org.openqa.selenium.WebElement;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Checks that what a person sees on a staff portal screen follows their privileges: a user whose role may only VIEW roles
 * and users must see the lists but no button to create, change or delete. The test user and role are created through the
 * UAM API as the QA admin and removed again after the scenario.
 */
public class StaffAccessSteps {
    private static final String TEST_PASSWORD = "Qa!Test#2026xA9";
    private static final By CREATE_BUTTON = By.cssSelector("button.table-create-btn");
    private static final By ROW_ACTION = By.cssSelector("button.row-action-btn");
    private static final By ROW = By.cssSelector("table tbody tr");

    private final StaffPortalSteps portal;
    private final Browser browser;
    private final UamClient uam = new UamClient();
    private String adminToken;
    private String username;
    private final List<String> userIds = new ArrayList<>();
    private final List<String> roleIds = new ArrayList<>();

    public StaffAccessSteps(StaffPortalSteps portal, Browser browser) {
        this.portal = portal;
        this.browser = browser;
    }

    @Given("a staff user whose role may only view roles and users exists")
    public void viewOnlyUserExists() {
        Response signIn = uam.login(Config.require("admin.username"), Config.require("admin.password"));
        adminToken = UamClient.tokenOf(signIn);
        assertThat(adminToken).as("QA admin token").isNotBlank();

        String roleCode = unique("QA_VIEW").toUpperCase();
        Map<String, Object> role = new LinkedHashMap<>();
        role.put("code", roleCode);
        role.put("name", "QA view-only role");
        role.put("description", "Created by the QA automation; safe to delete");
        role.put("permissions", Set.of("ROLE_LIST", "ROLE_READ", "USER_LIST", "USER_READ"));
        role.put("systemRole", false);
        Response roleResponse = uam.call("POST", UamClient.ROLES_PATH, adminToken, role);
        assertThat(roleResponse.statusCode()).as("creating the view-only role").isEqualTo(201);
        roleIds.add(0, roleResponse.jsonPath().getString("responseObject.id"));

        username = unique("qa_view");
        Map<String, Object> user = new LinkedHashMap<>();
        user.put("username", username);
        user.put("password", TEST_PASSWORD);
        user.put("fullName", "QA View Only");
        user.put("userType", "ADMIN");
        user.put("email", username + "@example.com");
        String clock = Long.toString(System.nanoTime());
        user.put("phoneNumber", "98" + clock.substring(Math.max(0, clock.length() - 8)));
        user.put("roles", List.of(roleCode));
        user.put("status", "ACTIVE");
        Response userResponse = uam.call("POST", UamClient.USERS_PATH, adminToken, user);
        assertThat(userResponse.statusCode()).as("creating the view-only user").isEqualTo(201);
        userIds.add(0, userResponse.jsonPath().getString("responseObject.id"));
    }

    @When("I sign in to the staff portal as that view-only user")
    public void signInAsViewOnlyUser() {
        portal.openSignIn();
        portal.signInWith(username, TEST_PASSWORD);
        portal.waitFor(d -> !d.getCurrentUrl().contains("/auth/login"));
    }

    @Then("the page shows a list but no button to create anything")
    public void noCreateButton() {
        waitForList();
        assertThat(browser.driver().findElements(CREATE_BUTTON)).as("create buttons a view-only user can see").isEmpty();
    }

    @Then("the page offers a button to create something")
    public void hasCreateButton() {
        waitForList();
        assertThat(browser.driver().findElements(CREATE_BUTTON)).as("create buttons the admin can see").isNotEmpty();
    }

    @Then("no row has more than {int} action buttons")
    public void rowActionsAtMost(int allowed) {
        waitForList();
        List<WebElement> rows = browser.driver().findElements(ROW);
        for (WebElement row : rows) {
            assertThat(row.findElements(ROW_ACTION)).as("action buttons in one row of the list").hasSizeLessThanOrEqualTo(allowed);
        }
    }

    @Then("the page is not the sign-in page")
    public void notSignIn() {
        assertThat(browser.driver().getCurrentUrl()).as("page opened for the view-only user").doesNotContain("/auth/login");
    }

    @After(order = 100)
    public void removeTestData() {
        if (adminToken == null) {
            return;
        }
        userIds.forEach(id -> quietly(UamClient.USERS_PATH + "/" + id));
        roleIds.forEach(id -> quietly(UamClient.ROLES_PATH + "/" + id));
    }

    private void waitForList() {
        portal.waitFor(d -> !d.findElements(By.cssSelector("table")).isEmpty()
                || !d.findElements(CREATE_BUTTON).isEmpty()
                || !d.findElement(By.tagName("body")).getText().isBlank());
        pause(1500);   // let the rows and the privilege-guarded buttons settle
    }

    private void quietly(String path) {
        try {
            uam.call("DELETE", path, adminToken, null);
        } catch (RuntimeException ignored) {
            // The next run uses fresh unique names, so a leftover does no harm.
        }
    }

    private static String unique(String prefix) {
        return prefix + "_" + Long.toString(System.nanoTime(), 36);
    }

    private static void pause(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
