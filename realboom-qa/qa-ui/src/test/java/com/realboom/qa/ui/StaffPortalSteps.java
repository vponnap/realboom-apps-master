package com.realboom.qa.ui;

import com.realboom.qa.core.Config;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import org.openqa.selenium.By;
import org.openqa.selenium.WebDriver;
import org.openqa.selenium.support.ui.WebDriverWait;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;

/** Steps for the staff portal (Rider_Web): the sign-in screen, the redirect for visitors and the screens a signed-in admin reaches. */
public class StaffPortalSteps {
    private static final By EMAIL = By.id("email");
    private static final By PASSWORD = By.id("password");
    private static final By SUBMIT = By.cssSelector("button.login-submit");

    private final Browser browser;

    public StaffPortalSteps(Browser browser) {
        this.browser = browser;
    }

    @Given("I open the staff sign-in page")
    public void openSignIn() {
        open("/auth/login");
        waitFor(d -> !d.findElements(EMAIL).isEmpty());
    }

    @Given("I open the staff portal page {string} without signing in")
    public void openWithoutSigningIn(String path) {
        open(path);
    }

    @Given("I am signed in to the staff portal as the QA admin")
    public void signedIn() {
        openSignIn();
        signInWith(Config.require("admin.username"), Config.require("admin.password"));
        waitFor(d -> !d.getCurrentUrl().contains("/auth/login"));
    }

    @When("I sign in to the staff portal with the QA admin account")
    public void signInAsAdmin() {
        signInWith(Config.require("admin.username"), Config.require("admin.password"));
    }

    @When("I sign in to the staff portal as {string} with password {string}")
    public void signInAs(String username, String password) {
        signInWith(username, password);
    }

    @When("I choose to reset a forgotten password")
    public void chooseForgotPassword() {
        browser.driver().findElement(By.cssSelector("button.text-button")).click();
    }

    @When("I open the staff portal page {string}")
    public void openPage(String path) {
        open(path);
    }

    @Then("the sign-in form asks for an identifier and a password")
    public void formIsShown() {
        assertThat(browser.driver().findElements(EMAIL)).as("identifier field").isNotEmpty();
        assertThat(browser.driver().findElements(PASSWORD)).as("password field").isNotEmpty();
        assertThat(browser.driver().findElements(SUBMIT)).as("sign-in button").isNotEmpty();
    }

    @Then("the sign-in button is disabled until the form is filled in")
    public void buttonDisabledWhenEmpty() {
        assertThat(browser.driver().findElement(SUBMIT).isEnabled()).as("button enabled on an empty form").isFalse();
    }

    @Then("I am taken to the staff portal home")
    public void landsOnPortal() {
        waitFor(d -> !d.getCurrentUrl().contains("/auth/login"));
        assertThat(browser.driver().getCurrentUrl()).as("page after signing in").doesNotContain("/auth/login");
    }

    @Then("I stay on the sign-in page")
    public void staysOnSignIn() {
        // Give a wrongly accepted sign-in time to navigate away before concluding that it was refused.
        pause(3000);
        assertThat(browser.driver().getCurrentUrl()).as("page after a refused sign-in").contains("/auth/login");
        assertThat(browser.driver().findElements(PASSWORD)).as("password field still shown").isNotEmpty();
    }

    @Then("I am sent to the sign-in page")
    public void sentToSignIn() {
        waitFor(d -> d.getCurrentUrl().contains("/auth/login"));
        assertThat(browser.driver().getCurrentUrl()).contains("/auth/login");
    }

    @Then("I am taken to the forgot password page")
    public void onForgotPassword() {
        waitFor(d -> d.getCurrentUrl().contains("/auth/forgot-password"));
        assertThat(browser.driver().getCurrentUrl()).contains("/auth/forgot-password");
    }

    @Then("the page shows {string}")
    public void pageShows(String text) {
        waitFor(d -> d.findElement(By.tagName("body")).getText().toLowerCase().contains(text.toLowerCase()));
        assertThat(browser.driver().getCurrentUrl()).as("not sent back to sign-in").doesNotContain("/auth/login");
    }

    void signInWith(String username, String password) {
        WebDriver driver = browser.driver();
        driver.findElement(EMAIL).clear();
        driver.findElement(EMAIL).sendKeys(username);
        ActionLog.entered("user name", username, false);
        driver.findElement(PASSWORD).clear();
        driver.findElement(PASSWORD).sendKeys(password);
        ActionLog.entered("password", password, true);
        waitFor(d -> d.findElement(SUBMIT).isEnabled());
        driver.findElement(SUBMIT).click();
        ActionLog.clicked("login button");
    }

    void open(String path) {
        String base = Config.require("ops.web.url").replaceAll("/+$", "");
        ActionLog.opened(base + path);
        browser.driver().get(base + path);
    }

    void waitFor(java.util.function.Function<WebDriver, Boolean> condition) {
        new WebDriverWait(browser.driver(), Duration.ofSeconds(20)).until(condition::apply);
    }

    private static void pause(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
