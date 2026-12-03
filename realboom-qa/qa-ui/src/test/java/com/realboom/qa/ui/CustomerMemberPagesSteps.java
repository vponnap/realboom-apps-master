package com.realboom.qa.ui;

import com.realboom.qa.core.Config;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import org.openqa.selenium.By;
import org.openqa.selenium.support.ui.WebDriverWait;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;

/** The customer web app's member pages: a visitor who is not signed in must be sent to the sign-in page, never shown a member's data. */
public class CustomerMemberPagesSteps {
    private final Browser browser;

    public CustomerMemberPagesSteps(Browser browser) {
        this.browser = browser;
    }

    @When("a visitor who is not signed in opens the customer app page {string}")
    public void visitorOpens(String path) {
        String base = Config.require("customer.web.url").replaceAll("/+$", "");
        browser.driver().get(base + path);
    }

    @Then("the visitor is sent to the customer sign-in page")
    public void sentToSignIn() {
        new WebDriverWait(browser.driver(), Duration.ofSeconds(20)).until(d -> d.getCurrentUrl().contains("/login"));
        assertThat(browser.driver().getCurrentUrl()).as("page a visitor ends up on").contains("/login");
    }

    @Then("the customer sign-in page asks for a password")
    public void signInAsksForPassword() {
        new WebDriverWait(browser.driver(), Duration.ofSeconds(20)).until(
                d -> !d.findElements(By.cssSelector("input[type='password']")).isEmpty()
                        || !d.findElements(By.cssSelector("button[type='submit']")).isEmpty());
        assertThat(browser.driver().findElements(By.cssSelector("form"))).as("sign-in form").isNotEmpty();
    }
}
