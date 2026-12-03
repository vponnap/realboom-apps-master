package com.realboom.qa.ui;

import com.realboom.qa.core.Config;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import org.openqa.selenium.By;
import org.openqa.selenium.JavascriptExecutor;
import org.openqa.selenium.support.ui.WebDriverWait;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;

public class CustomerAppSteps {
    private final Browser browser;

    public CustomerAppSteps(Browser browser) {
        this.browser = browser;
    }

    @Given("I open the customer web app")
    public void openCustomerApp() {
        browser.driver().get(Config.require("customer.web.url"));
    }

    @When("the page has finished loading")
    public void waitForLoad() {
        new WebDriverWait(browser.driver(), Duration.ofSeconds(20)).until(
                d -> "complete".equals(((JavascriptExecutor) d).executeScript("return document.readyState")));
    }

    @Then("the app shows a page, not an error")
    public void pageIsShown() {
        // An Angular app draws after the page "loads": wait for something visible instead of reading too early.
        new WebDriverWait(browser.driver(), Duration.ofSeconds(15)).until(
                d -> !d.findElement(By.tagName("body")).getText().isBlank() && !d.getTitle().isBlank());
        String text = browser.driver().findElement(By.tagName("body")).getText();
        assertThat(browser.driver().getTitle()).as("page title").isNotBlank();
        assertThat(text).as("visible page text").isNotBlank();
        assertThat(text.toLowerCase()).as("page text").doesNotContain("502 bad gateway").doesNotContain("cannot get /");
    }

    @Given("I open the customer web app page {string}")
    public void openPage(String path) {
        String base = Config.require("customer.web.url").replaceAll("/+$", "");
        browser.driver().get(base + path);
        waitForLoad();
    }

    @Then("the page offers a link to the {word} page")
    public void linkToLegalPage(String which) {
        String href = "/legal/" + which.toLowerCase();
        new WebDriverWait(browser.driver(), Duration.ofSeconds(15)).until(
                d -> !d.findElements(By.cssSelector("a[href*='" + href + "']")).isEmpty());
        assertThat(browser.driver().findElements(By.cssSelector("a[href*='" + href + "']")))
                .as("links to " + href).isNotEmpty();
    }

    @Then("the page has a heading and readable content")
    public void headingAndContent() {
        new WebDriverWait(browser.driver(), Duration.ofSeconds(15)).until(
                d -> !d.findElements(By.cssSelector("h1")).isEmpty() && !d.findElement(By.cssSelector("h1")).getText().isBlank());
        String text = browser.driver().findElement(By.tagName("body")).getText();
        assertThat(text.length()).as("amount of visible text").isGreaterThan(500);
    }

    @Then("the page has no unfilled placeholders such as [Company name]")
    public void noPlaceholders() {
        // Read the text only once the document has drawn; an early read would find nothing and "pass" by accident.
        headingAndContent();
        String text = browser.driver().findElement(By.tagName("body")).getText();
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("\\[[A-Za-z][^\\]]{1,60}\\]").matcher(text);
        java.util.List<String> found = new java.util.ArrayList<>();
        while (m.find()) {
            found.add(m.group());
        }
        assertThat(found).as("placeholders still in the text (fill the branding JSON)").isEmpty();
    }
}
