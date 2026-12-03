package com.realboom.qa.ui;

import com.realboom.qa.core.Config;
import com.realboom.qa.core.UamClient;
import io.cucumber.java.After;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import io.restassured.response.Response;
import org.openqa.selenium.By;
import org.openqa.selenium.WebElement;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The "create a role" flow on the staff portal: the new-role page is filled in and saved the way a person would, then the
 * role is checked through the UAM API, and removed again afterwards.
 */
public class StaffRoleFlowSteps {
    private static final String NEW_ROLE_PATH = "/access-management/roles/new";
    private static final By FIELDS = By.cssSelector(".role-step__grid .field input");
    private static final By SAVE = By.cssSelector(".tf-page-header button.btn-primary");

    private final StaffPortalSteps portal;
    private final Browser browser;
    private final UamClient uam = new UamClient();
    private String roleCode;
    private String adminToken;

    public StaffRoleFlowSteps(StaffPortalSteps portal, Browser browser) {
        this.portal = portal;
        this.browser = browser;
    }

    @When("I open the new role form")
    public void openForm() {
        portal.open(NEW_ROLE_PATH);
        portal.waitFor(d -> d.findElements(FIELDS).size() >= 2);
    }

    @When("I enter a unique role code and the name {string}")
    public void fillForm(String name) {
        roleCode = ("QA_UI_" + Long.toString(System.nanoTime(), 36)).toUpperCase();
        List<WebElement> fields = browser.driver().findElements(FIELDS);
        fields.get(0).sendKeys(roleCode);
        fields.get(1).sendKeys(name);
    }

    @When("I save the role")
    public void save() {
        portal.waitFor(d -> d.findElement(SAVE).isEnabled());
        browser.driver().findElement(SAVE).click();
        // After a successful save the page goes back to the list of roles.
        portal.waitFor(d -> !d.getCurrentUrl().contains("/roles/new"));
    }

    @Then("I am back on the list of roles")
    public void backOnList() {
        assertThat(browser.driver().getCurrentUrl()).as("page after saving").contains("/access-management/roles").doesNotContain("/new");
    }

    @Then("the role exists on the server")
    public void roleExists() {
        Response response = uam.call("GET", UamClient.ROLES_PATH + "?code=" + roleCode, adminToken(), null);
        assertThat(response.statusCode()).as("HTTP status of the role search").isEqualTo(200);
        assertThat(response.asString()).as("the saved role").contains(roleCode);
    }

    @Then("the save button is disabled")
    public void saveDisabled() {
        assertThat(browser.driver().findElement(SAVE).isEnabled()).as("save button on an empty form").isFalse();
    }

    @After(order = 100)
    public void removeRole() {
        if (roleCode == null || adminToken == null) {
            return;
        }
        try {
            Response found = uam.call("GET", UamClient.ROLES_PATH + "?code=" + roleCode, adminToken, null);
            String id = found.jsonPath().getString("responseObject.content[0].id");
            if (id == null) {
                id = found.jsonPath().getString("responseObject[0].id");
            }
            if (id != null) {
                uam.call("DELETE", UamClient.ROLES_PATH + "/" + id, adminToken, null);
            }
        } catch (RuntimeException ignored) {
            // The next run uses a fresh unique code, so a leftover role does no harm.
        }
    }

    private String adminToken() {
        if (adminToken == null) {
            adminToken = UamClient.tokenOf(uam.login(Config.require("admin.username"), Config.require("admin.password")));
            assertThat(adminToken).as("QA admin token").isNotBlank();
        }
        return adminToken;
    }
}
